const state = {
  token: localStorage.getItem("coldtrack.token"),
  participants: [],
  shipments: [],
  selectedShipment: null,
  observationTimeline: null,
  selectedImport: null,
  dataQualityReport: null,
  contractSnapshots: null,
  evidencePackages: null,
  diagnosticRuns: null,
  latestVerdict: null,
  dataQualityError: "",
  importError: "",
  sprintThreeError: "",
  contractSnapshotError: "",
  evidencePackageError: "",
  diagnosisError: "",
  nextObservationImportKey: newIdempotencyKey()
};

const byId = (id) => document.getElementById(id);
const escapeHtml = (value) => String(value ?? "").replace(/[&<>"']/g, (char) => ({
  "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#039;"
}[char]));

async function api(path, options = {}) {
  const { allowNotFound = false, headers = {}, ...fetchOptions } = options;
  const isFormData = fetchOptions.body instanceof FormData;
  const response = await fetch(path, {
    ...fetchOptions,
    headers: {
      ...(isFormData ? {} : { "Content-Type": "application/json" }),
      ...(state.token ? { Authorization: `Bearer ${state.token}` } : {}),
      ...headers
    }
  });
  if (response.status === 401 || response.status === 403) {
    logout();
    throw new Error("Please sign in again.");
  }
  if (response.status === 404 && allowNotFound) return null;
  if (!response.ok) {
    const body = await response.json().catch(() => ({}));
    throw new Error(body.message || `Request failed with status ${response.status}`);
  }
  return response.status === 204 ? null : response.json();
}

function newIdempotencyKey() {
  if (globalThis.crypto?.randomUUID) return `observation-import-${globalThis.crypto.randomUUID()}`;
  return `observation-import-${Date.now()}-${Math.random().toString(16).slice(2)}`;
}

function participantName(id) {
  return state.participants.find((participant) => participant.id === id)?.name || id || "Closed";
}

function formatDate(value) {
  return value ? new Date(value).toLocaleString() : "Not available";
}

function formatScore(value) {
  if (value === null || value === undefined) return "Not available";
  const numeric = Number(value);
  return Number.isNaN(numeric) ? escapeHtml(value) : `${Math.round(numeric * 100)}%`;
}

function compactId(value) {
  return value ? `${String(value).slice(0, 8)}...` : "Not available";
}

function toInstantOrNull(value) {
  if (!value) return null;
  const date = new Date(value);
  return Number.isNaN(date.getTime()) ? null : date.toISOString();
}

async function loadDashboard() {
  [state.participants, state.shipments] = await Promise.all([
    api("/api/participants"),
    api("/api/shipments")
  ]);
  renderParticipants();
  renderShipments();
  if (state.selectedShipment) await selectShipment(state.selectedShipment.id);
}

function renderParticipants() {
  byId("participant-list").innerHTML = state.participants
    .map((participant) => `<span class="tag">${escapeHtml(participant.name)} · ${escapeHtml(participant.role)}</span>`)
    .join("") || `<span class="muted">Add a participant to create a shipment.</span>`;
  byId("shipment-participant").innerHTML = state.participants
    .map((participant) => `<option value="${participant.id}">${escapeHtml(participant.name)} · ${escapeHtml(participant.role)}</option>`)
    .join("");
}

function renderShipments() {
  byId("shipment-list").innerHTML = state.shipments
    .map((shipment) => `
      <article class="shipment-card" data-id="${shipment.id}">
        <div>
          <h3>${escapeHtml(shipment.trackingReference)}</h3>
          <p>${escapeHtml(shipment.origin)} → ${escapeHtml(shipment.destination)}</p>
        </div>
        <span class="status ${shipment.status === "COMPLETED" ? "completed" : ""}">${escapeHtml(shipment.status)}</span>
      </article>`)
    .join("") || `<p class="muted">No shipments have been created yet.</p>`;
  document.querySelectorAll(".shipment-card").forEach((card) => {
    card.addEventListener("click", () => selectShipment(card.dataset.id));
  });
}

async function selectShipment(id) {
  state.selectedShipment = await api(`/api/shipments/${id}`);
  state.observationTimeline = null;
  state.selectedImport = null;
  state.dataQualityReport = null;
  state.contractSnapshots = null;
  state.evidencePackages = null;
  state.diagnosticRuns = null;
  state.latestVerdict = null;
  state.dataQualityError = "";
  state.importError = "";
  state.sprintThreeError = "";
  state.contractSnapshotError = "";
  state.evidencePackageError = "";
  state.diagnosisError = "";
  renderShipmentDetail();
  await loadShipmentEvidenceViews(id);
  if (state.selectedShipment?.id === id) renderShipmentDetail();
}

async function loadShipmentEvidenceViews(id) {
  await Promise.all([
    loadSprintTwoViews(id),
    loadSprintThreeViews(id)
  ]);
}

async function loadSprintTwoViews(id) {
  const [timeline, quality] = await Promise.all([
    api(`/api/shipments/${id}/observations?page=0&size=100`),
    api(`/api/shipments/${id}/data-quality`, { allowNotFound: true }).catch((error) => {
      state.dataQualityError = error.message;
      return null;
    })
  ]);
  if (state.selectedShipment?.id !== id) return;
  state.observationTimeline = timeline;
  state.dataQualityReport = quality;
}

async function loadSprintThreeViews(id) {
  state.sprintThreeError = "";
  try {
    const [contractSnapshots, evidencePackages, diagnosticRuns, latestVerdict] = await Promise.all([
      api(`/api/shipments/${id}/contract-snapshots?page=0&size=20`),
      api(`/api/shipments/${id}/evidence-packages?page=0&size=20`),
      api(`/api/shipments/${id}/diagnostic-runs?page=0&size=20`),
      api(`/api/shipments/${id}/verdicts/latest`, { allowNotFound: true })
    ]);
    if (state.selectedShipment?.id !== id) return;
    state.contractSnapshots = contractSnapshots;
    state.evidencePackages = evidencePackages;
    state.diagnosticRuns = diagnosticRuns;
    state.latestVerdict = latestVerdict;
  } catch (error) {
    if (state.selectedShipment?.id !== id) return;
    state.sprintThreeError = error.message;
  }
}

function renderShipmentDetail() {
  const shipment = state.selectedShipment;
  if (!shipment) return;
  const activeActions = shipment.status === "IN_TRANSIT" ? `
    <form id="transfer-form" class="actions">
      <label>Transfer custody to
        <select id="transfer-participant">
          ${state.participants.map((participant) =>
            `<option value="${participant.id}">${escapeHtml(participant.name)}</option>`).join("")}
        </select>
      </label>
      <button type="submit">Record handoff</button>
    </form>
    <button id="complete-button" class="secondary">Mark shipment completed</button>` : "";

  byId("shipment-detail").innerHTML = `
    <div class="timeline-head">
      <div><p class="eyebrow">Custody timeline</p><h2>${escapeHtml(shipment.trackingReference)}</h2></div>
      <span class="status ${shipment.status === "COMPLETED" ? "completed" : ""}">${escapeHtml(shipment.status)}</span>
    </div>
    <p class="muted">${escapeHtml(shipment.origin)} → ${escapeHtml(shipment.destination)}</p>
    <div class="timeline">
      ${shipment.custodyTimeline.map((window) => `
        <div class="timeline-row">
          <h3>${escapeHtml(participantName(window.participantId))}</h3>
          <p>Started: ${formatDate(window.startedAt)}</p>
          <p>${window.endedAt ? `Ended: ${formatDate(window.endedAt)}` : "Currently responsible"}</p>
        </div>`).join("")}
    </div>
    ${activeActions}
    ${renderObservationImportPanel()}
    ${renderObservationTimelinePanel()}
    ${renderDataQualityPanel()}
    ${renderSprintThreePanel()}`;
  byId("shipment-detail").classList.remove("hidden");
  byId("transfer-form")?.addEventListener("submit", transferCustody);
  byId("complete-button")?.addEventListener("click", completeShipment);
  byId("observation-import-form")?.addEventListener("submit", importObservations);
  byId("generate-idempotency-key")?.addEventListener("click", () => {
    state.nextObservationImportKey = newIdempotencyKey();
    renderShipmentDetail();
  });
  byId("refresh-sprint-two")?.addEventListener("click", () => run(async () => {
    await loadSprintTwoViews(state.selectedShipment.id);
    renderShipmentDetail();
  }));
  byId("refresh-sprint-three")?.addEventListener("click", () => run(async () => {
    await loadSprintThreeViews(state.selectedShipment.id);
    renderShipmentDetail();
  }));
  byId("contract-snapshot-form")?.addEventListener("submit", createContractSnapshot);
  byId("evidence-package-form")?.addEventListener("submit", createEvidencePackage);
  byId("diagnosis-form")?.addEventListener("submit", runDiagnosis);
}

function renderObservationImportPanel() {
  return `
    <section class="subpanel">
      <div class="section-heading">
        <div>
          <p class="eyebrow">Observations</p>
          <h2>CSV temperature import</h2>
        </div>
      </div>
      <form id="observation-import-form" class="stack">
        <label>CSV file
          <input id="observation-csv-file" type="file" accept=".csv,text/csv" required>
        </label>
        <div class="inline-actions">
          <label>Idempotency key
            <input id="observation-idempotency-key" value="${escapeHtml(state.nextObservationImportKey)}" required>
          </label>
          <button id="generate-idempotency-key" type="button" class="secondary">New key</button>
        </div>
        <button type="submit">Upload observations</button>
      </form>
      <p class="hint">Required CSV headers: <code>occurred_at</code>, <code>temperature_c</code>. Optional: <code>source_reference</code>.</p>
      <p class="error">${escapeHtml(state.importError)}</p>
      ${renderImportResult()}
    </section>`;
}

function renderImportResult() {
  const imported = state.selectedImport;
  if (!imported) {
    return `<p class="muted">No observation import selected for this shipment yet.</p>`;
  }
  const rejectedRows = (imported.rows || []).filter((row) => row.outcome === "REJECTED");
  const duplicateRows = (imported.rows || []).filter((row) => row.outcome === "DUPLICATE");
  return `
    <div class="result-card">
      <div class="metric-grid">
        ${metric("Status", imported.status)}
        ${metric("Total rows", imported.totalRowCount)}
        ${metric("Normalized", imported.normalizedRowCount)}
        ${metric("Rejected", imported.rejectedRowCount)}
        ${metric("Duplicates", imported.duplicateRowCount)}
      </div>
      <p class="muted">Batch ${escapeHtml(compactId(imported.batchId))} · checksum ${escapeHtml(compactId(imported.checksum))}</p>
      <h3>Rejected-row summary</h3>
      ${rejectedRows.length ? `
        <div class="table-list">
          ${rejectedRows.map((row) => `
            <div class="table-row warning">
              <strong>Row ${row.rowNumber}: ${escapeHtml(row.rejectionReason)}</strong>
              <span>${escapeHtml(row.rawContent)}</span>
            </div>`).join("")}
        </div>` : `<p class="muted">No rejected rows.</p>`}
      ${duplicateRows.length ? `<p class="muted">${duplicateRows.length} duplicate row(s) preserved without appending another observation.</p>` : ""}
    </div>`;
}

function renderObservationTimelinePanel() {
  const timeline = state.observationTimeline;
  return `
    <section class="subpanel">
      <div class="section-heading">
        <div>
          <p class="eyebrow">Normalized evidence</p>
          <h2>Observation timeline</h2>
        </div>
        <button id="refresh-sprint-two" type="button" class="secondary">Refresh Sprint 2</button>
      </div>
      ${timeline ? renderObservationRows(timeline) : `<p class="muted">Loading observation timeline...</p>`}
    </section>`;
}

function renderObservationRows(timeline) {
  if (!timeline.observations?.length) {
    return `<p class="muted">No normalized observations recorded for this shipment.</p>`;
  }
  return `
    <div class="table-list">
      ${timeline.observations.map((observation) => `
        <div class="table-row">
          <strong>${escapeHtml(observation.temperatureCelsius)} °C</strong>
          <span>${formatDate(observation.occurredAt)} · ${escapeHtml(observation.sourceReference || observation.source)}</span>
          <span class="muted">Batch ${escapeHtml(compactId(observation.batchId))}</span>
        </div>`).join("")}
    </div>
    <p class="muted">${timeline.totalCount} normalized observation(s).${timeline.hasNext ? " More observations are available through pagination." : ""}</p>`;
}

function renderDataQualityPanel() {
  const report = state.dataQualityReport;
  return `
    <section class="subpanel">
      <div class="section-heading">
        <div>
          <p class="eyebrow">Data quality</p>
          <h2>Latest trust report</h2>
        </div>
      </div>
      ${state.dataQualityError ? `<p class="error">${escapeHtml(state.dataQualityError)}</p>` : ""}
      ${report ? renderQualityReport(report) : `<p class="muted">No completed quality assessment yet. Refresh after the outbox relay processes the import.</p>`}
    </section>`;
}

function renderQualityReport(report) {
  return `
    <div class="result-card">
      <div class="metric-grid">
        ${metric("Confidence", formatScore(report.confidenceScore))}
        ${metric("Policy", report.policyVersion)}
        ${metric("Anomalies", report.anomalyCount)}
        ${metric("Gap penalty", report.gapPenalty)}
        ${metric("Unordered penalty", report.unorderedPenalty)}
      </div>
      <p class="muted">Evaluated ${formatDate(report.evaluatedAt)} · batch ${escapeHtml(compactId(report.batchId))}</p>
      <h3>Quality anomalies</h3>
      ${report.anomalies?.length ? `
        <div class="table-list">
          ${report.anomalies.map((anomaly) => `
            <div class="table-row warning">
              <strong>${escapeHtml(anomaly.type)}</strong>
              <span>${escapeHtml(anomaly.explanation)}</span>
              <span class="muted">${escapeHtml(affectedReference(anomaly))}</span>
            </div>`).join("")}
        </div>` : `<p class="muted">No anomalies detected.</p>`}
    </div>`;
}

function metric(label, value) {
  return `
    <div class="metric">
      <span>${escapeHtml(label)}</span>
      <strong>${escapeHtml(value)}</strong>
    </div>`;
}

function affectedReference(anomaly) {
  if (anomaly.gapStart && anomaly.gapEnd) {
    return `Gap ${formatDate(anomaly.gapStart)} to ${formatDate(anomaly.gapEnd)}`;
  }
  if (anomaly.rowId && anomaly.observationId) {
    return `Row ${compactId(anomaly.rowId)}, observation ${compactId(anomaly.observationId)}`;
  }
  if (anomaly.rowId) return `Row ${compactId(anomaly.rowId)}`;
  if (anomaly.observationId) return `Observation ${compactId(anomaly.observationId)}`;
  return anomaly.affectedReferenceKind || "Evidence reference";
}

function renderSprintThreePanel() {
  return `
    <section class="subpanel">
      <div class="section-heading">
        <div>
          <p class="eyebrow">Sprint 3</p>
          <h2>Evidence and diagnosis</h2>
        </div>
        <button id="refresh-sprint-three" type="button" class="secondary">Refresh Sprint 3</button>
      </div>
      ${state.sprintThreeError ? `<p class="error">${escapeHtml(state.sprintThreeError)}</p>` : ""}
      <div class="stage-grid">
        ${renderContractSnapshotPanel()}
        ${renderEvidencePackagePanel()}
      </div>
      ${renderDiagnosisPanel()}
      ${renderLatestVerdictPanel()}
    </section>`;
}

function renderContractSnapshotPanel() {
  const snapshots = contractSnapshots();
  const latest = snapshots[0];
  return `
    <div class="result-card">
      <div class="section-heading compact">
        <div>
          <p class="eyebrow">Contract</p>
          <h3>Snapshot</h3>
        </div>
        ${latest ? `<span class="tag">v${escapeHtml(latest.version)}</span>` : `<span class="tag">None</span>`}
      </div>
      <form id="contract-snapshot-form" class="stack">
        <label>Source label
          <input id="contract-source-label" value="Cold-chain agreement" required>
        </label>
        <div class="form-grid">
          <label>Minimum °C
            <input id="contract-min-temp" type="number" step="0.1" value="2.0" required>
          </label>
          <label>Maximum °C
            <input id="contract-max-temp" type="number" step="0.1" value="8.0" required>
          </label>
        </div>
        <label>Maximum excursion duration
          <input id="contract-max-excursion" value="PT30M" required>
        </label>
        <div class="form-grid">
          <label>Responsible party
            <select id="contract-party-type">
              <option value="SUPPLIER">Supplier</option>
              <option value="CARRIER">Carrier</option>
              <option value="RETAILER_INTERNAL">Retailer internal</option>
              <option value="UNKNOWN">Unknown</option>
            </select>
          </label>
          <label>Responsible participant
            <select id="contract-responsible-participant">
              <option value="">No participant reference</option>
              ${state.participants.map((participant) =>
                `<option value="${participant.id}">${escapeHtml(participant.name)} · ${escapeHtml(participant.role)}</option>`).join("")}
            </select>
          </label>
        </div>
        <button type="submit">${latest ? "Capture superseding snapshot" : "Create contract snapshot"}</button>
      </form>
      <p class="error">${escapeHtml(state.contractSnapshotError)}</p>
      ${latest ? renderContractSnapshotSummary(latest) : `<p class="muted">No contract snapshot has been captured for this shipment.</p>`}
    </div>`;
}

function renderEvidencePackagePanel() {
  const snapshots = contractSnapshots();
  const packages = evidencePackages();
  const latestPackage = packages[0];
  return `
    <div class="result-card">
      <div class="section-heading compact">
        <div>
          <p class="eyebrow">Evidence</p>
          <h3>Sealed package</h3>
        </div>
        ${latestPackage ? `<span class="tag">v${escapeHtml(latestPackage.version)}</span>` : `<span class="tag">None</span>`}
      </div>
      <form id="evidence-package-form" class="stack">
        <label>Contract snapshot
          <select id="evidence-contract-snapshot" ${snapshots.length ? "" : "disabled"}>
            ${snapshots.map((snapshot) =>
              `<option value="${snapshot.snapshotId}">v${escapeHtml(snapshot.version)} · ${escapeHtml(compactId(snapshot.snapshotId))}</option>`).join("")}
          </select>
        </label>
        <div class="form-grid">
          <label>Observation range from
            <input id="evidence-from" type="datetime-local">
          </label>
          <label>Observation range to
            <input id="evidence-to" type="datetime-local">
          </label>
        </div>
        <label>Diagnosis policy
          <select id="evidence-diagnosis-policy">
            <option value="DIAGNOSIS_POLICY_V1">DIAGNOSIS_POLICY_V1</option>
          </select>
        </label>
        <button type="submit" ${snapshots.length ? "" : "disabled"}>Create evidence package</button>
      </form>
      <p class="error">${escapeHtml(state.evidencePackageError)}</p>
      ${latestPackage ? renderEvidencePackageSummary(latestPackage) : `<p class="muted">No sealed evidence package has been created for this shipment.</p>`}
    </div>`;
}

function renderDiagnosisPanel() {
  const packages = evidencePackages();
  const runs = diagnosticRuns();
  const latestRun = runs[0];
  return `
    <div class="result-card">
      <div class="section-heading compact">
        <div>
          <p class="eyebrow">Diagnosis</p>
          <h3>Diagnostic run</h3>
        </div>
        ${latestRun ? `<span class="tag">${escapeHtml(latestRun.outcome)}</span>` : `<span class="tag">None</span>`}
      </div>
      <form id="diagnosis-form" class="actions">
        <label>Evidence package
          <select id="diagnosis-evidence-package" ${packages.length ? "" : "disabled"}>
            ${packages.map((evidencePackage) =>
              `<option value="${evidencePackage.packageId}">v${escapeHtml(evidencePackage.version)} · ${escapeHtml(compactId(evidencePackage.packageId))}</option>`).join("")}
          </select>
        </label>
        <button type="submit" ${packages.length ? "" : "disabled"}>Run diagnosis</button>
      </form>
      <p class="error">${escapeHtml(state.diagnosisError)}</p>
      ${latestRun ? renderDiagnosticRunSummary(latestRun) : `<p class="muted">No diagnostic run has been completed for this shipment.</p>`}
    </div>`;
}

function renderLatestVerdictPanel() {
  const verdict = state.latestVerdict;
  return `
    <div class="result-card">
      <div class="section-heading compact">
        <div>
          <p class="eyebrow">Verdict</p>
          <h3>Latest responsibility view</h3>
        </div>
        ${verdict ? `<span class="tag">${escapeHtml(verdict.verdictType)}</span>` : `<span class="tag">Pending</span>`}
      </div>
      ${verdict ? renderVerdictSummary(verdict) : `<p class="muted">No verdict has been issued yet. Refresh after the diagnosis event is relayed.</p>`}
    </div>`;
}

function renderContractSnapshotSummary(snapshot) {
  return `
    <div class="summary-block">
      <p class="muted">Snapshot ${escapeHtml(compactId(snapshot.snapshotId))} · captured ${formatDate(snapshot.capturedAt)}</p>
      <div class="table-list">
        ${(snapshot.terms || []).map((term) => `
          <div class="table-row">
            <strong>${escapeHtml(term.termType)}</strong>
            <span>${escapeHtml(term.description)}</span>
            <span class="muted">${escapeHtml(termDetail(term))}</span>
          </div>`).join("")}
      </div>
    </div>`;
}

function renderEvidencePackageSummary(evidencePackage) {
  return `
    <div class="summary-block">
      <div class="metric-grid compact-metrics">
        ${metric("Manifest", compactId(evidencePackage.manifestChecksum))}
        ${metric("Items", evidencePackage.manifestItemCount)}
        ${metric("Policy", evidencePackage.policyVersionSet?.diagnosisPolicyVersion || "Not available")}
      </div>
      <p class="muted">Package ${escapeHtml(compactId(evidencePackage.packageId))} · sealed ${formatDate(evidencePackage.sealedAt)}</p>
      <div class="trace-list">
        ${(evidencePackage.manifestItems || []).slice(0, 6).map((item) => `
          <span>${escapeHtml(item.sourceModule)} · ${escapeHtml(item.referenceType)}</span>`).join("")}
      </div>
    </div>`;
}

function renderDiagnosticRunSummary(run) {
  return `
    <div class="summary-block">
      <div class="metric-grid compact-metrics">
        ${metric("Outcome", run.outcome)}
        ${metric("Input hash", compactId(run.diagnosticInputHash))}
        ${metric("Rules", run.ruleEvaluations?.length || 0)}
      </div>
      <p class="muted">Run ${escapeHtml(compactId(run.runId))} · completed ${formatDate(run.completedAt)}</p>
      <div class="table-list">
        ${(run.ruleEvaluations || []).map((rule) => `
          <div class="table-row ${rule.result === "PASSED" ? "" : "warning"}">
            <strong>${escapeHtml(rule.ruleId)} · ${escapeHtml(rule.result)}</strong>
            <span>${escapeHtml(rule.explanation)}</span>
            <span class="muted">${rule.evidenceReferences?.length || 0} evidence reference(s)</span>
          </div>`).join("")}
      </div>
    </div>`;
}

function renderVerdictSummary(verdict) {
  return `
    <div class="summary-block">
      <div class="metric-grid compact-metrics">
        ${metric("Verdict", verdict.verdictType)}
        ${metric("Run", compactId(verdict.diagnosticRunId))}
        ${metric("Issued", formatDate(verdict.issuedAt))}
      </div>
      <div class="table-list">
        ${(verdict.attributions || []).map(renderAttribution).join("")}
      </div>
    </div>`;
}

function renderAttribution(attribution) {
  const evidenceCount = attribution.evidenceReferences?.length || 0;
  const ruleCount = attribution.ruleReferences?.length || 0;
  return `
    <div class="table-row">
      <strong>${escapeHtml(attribution.responsiblePartyType)} · ${escapeHtml(attribution.responsibilityPercentage)}%</strong>
      <span>${escapeHtml(attribution.explanation)}</span>
      <span class="muted">Confidence ${escapeHtml(attribution.attributionConfidence)} · ${evidenceCount} evidence reference(s) · ${ruleCount} rule reference(s)</span>
      <div class="trace-list">
        ${(attribution.ruleReferences || []).map((rule) => `<span>Rule ${escapeHtml(rule)}</span>`).join("")}
        ${(attribution.evidenceReferences || []).slice(0, 4).map((reference) =>
          `<span>${escapeHtml(reference.sourceModule)} · ${escapeHtml(reference.referenceType)}</span>`).join("")}
      </div>
    </div>`;
}

function contractSnapshots() {
  return state.contractSnapshots?.snapshots || [];
}

function evidencePackages() {
  return state.evidencePackages?.packages || [];
}

function diagnosticRuns() {
  return state.diagnosticRuns?.diagnosticRuns || [];
}

function termDetail(term) {
  if (term.termType === "TEMPERATURE_RANGE") {
    return `${term.minimumTemperatureCelsius}°C to ${term.maximumTemperatureCelsius}°C`;
  }
  if (term.termType === "MAX_EXCURSION_DURATION") {
    return term.maxExcursionDuration || "No duration";
  }
  if (term.termType === "RESPONSIBLE_PARTY_RULE") {
    const participant = term.responsibleParticipantId ? ` · ${participantName(term.responsibleParticipantId)}` : "";
    return `${term.responsiblePartyType || "UNKNOWN"}${participant}`;
  }
  return term.handlingRequirement || term.clauseReference || "Contract term";
}

async function transferCustody(event) {
  event.preventDefault();
  await run(async () => {
    await api(`/api/shipments/${state.selectedShipment.id}/custody-transfers`, {
      method: "POST",
      body: JSON.stringify({ toParticipantId: byId("transfer-participant").value })
    });
    await loadDashboard();
  });
}

async function completeShipment() {
  await run(async () => {
    await api(`/api/shipments/${state.selectedShipment.id}/complete`, {
      method: "POST",
      body: JSON.stringify({})
    });
    await loadDashboard();
  });
}

async function importObservations(event) {
  event.preventDefault();
  const file = byId("observation-csv-file").files[0];
  const idempotencyKey = byId("observation-idempotency-key").value.trim();
  if (!file) {
    state.importError = "Choose a CSV file before uploading.";
    renderShipmentDetail();
    return;
  }
  if (!idempotencyKey) {
    state.importError = "Idempotency key is required.";
    renderShipmentDetail();
    return;
  }

  state.importError = "";
  try {
    const formData = new FormData();
    formData.append("file", file);
    const result = await api(`/api/shipments/${state.selectedShipment.id}/observations/import`, {
      method: "POST",
      headers: { "Idempotency-Key": idempotencyKey },
      body: formData
    });
    state.selectedImport = await api(
      `/api/shipments/${state.selectedShipment.id}/observations/imports/${result.batchId}?page=0&size=200`
    );
    state.nextObservationImportKey = newIdempotencyKey();
    await loadSprintTwoViews(state.selectedShipment.id);
  } catch (error) {
    state.importError = error.message;
  }
  renderShipmentDetail();
}

async function createContractSnapshot(event) {
  event.preventDefault();
  const latest = contractSnapshots()[0];
  const sourceLabel = byId("contract-source-label").value.trim();
  const minimumTemperatureCelsius = Number(byId("contract-min-temp").value);
  const maximumTemperatureCelsius = Number(byId("contract-max-temp").value);
  const maxExcursionDuration = byId("contract-max-excursion").value.trim();
  const responsiblePartyType = byId("contract-party-type").value;
  const responsibleParticipantId = byId("contract-responsible-participant").value || null;

  if (!sourceLabel || !maxExcursionDuration) {
    state.contractSnapshotError = "Source label and excursion duration are required.";
    renderShipmentDetail();
    return;
  }
  if (Number.isNaN(minimumTemperatureCelsius) || Number.isNaN(maximumTemperatureCelsius)) {
    state.contractSnapshotError = "Temperature range must use numeric values.";
    renderShipmentDetail();
    return;
  }

  state.contractSnapshotError = "";
  byId("app-error").textContent = "";
  try {
    await api(`/api/shipments/${state.selectedShipment.id}/contract-snapshots`, {
      method: "POST",
      body: JSON.stringify({
        supersededSnapshotId: latest?.snapshotId || null,
        terms: [
          {
            termType: "TEMPERATURE_RANGE",
            sourceLabel,
            description: `Shipment must remain between ${minimumTemperatureCelsius}C and ${maximumTemperatureCelsius}C.`,
            minimumTemperatureCelsius,
            maximumTemperatureCelsius,
            clauseReference: "FRONTEND-TEMP-RANGE"
          },
          {
            termType: "MAX_EXCURSION_DURATION",
            sourceLabel,
            description: `Temperature excursions may not exceed ${maxExcursionDuration}.`,
            maxExcursionDuration,
            clauseReference: "FRONTEND-EXCURSION"
          },
          {
            termType: "RESPONSIBLE_PARTY_RULE",
            sourceLabel,
            description: "Responsibility follows the selected deterministic party rule.",
            responsiblePartyType,
            responsibleParticipantId: responsiblePartyType === "UNKNOWN" ? null : responsibleParticipantId,
            clauseReference: "FRONTEND-RESPONSIBILITY"
          }
        ]
      })
    });
    await loadSprintThreeViews(state.selectedShipment.id);
  } catch (error) {
    state.contractSnapshotError = error.message;
  }
  renderShipmentDetail();
}

async function createEvidencePackage(event) {
  event.preventDefault();
  const contractSnapshotId = byId("evidence-contract-snapshot")?.value;
  if (!contractSnapshotId) {
    state.evidencePackageError = "A contract snapshot is required before creating evidence.";
    renderShipmentDetail();
    return;
  }

  state.evidencePackageError = "";
  byId("app-error").textContent = "";
  try {
    await api(`/api/shipments/${state.selectedShipment.id}/evidence-packages`, {
      method: "POST",
      body: JSON.stringify({
        contractSnapshotId,
        diagnosisPolicyVersion: byId("evidence-diagnosis-policy").value,
        from: toInstantOrNull(byId("evidence-from").value),
        to: toInstantOrNull(byId("evidence-to").value)
      })
    });
    await loadSprintThreeViews(state.selectedShipment.id);
  } catch (error) {
    state.evidencePackageError = error.message;
  }
  renderShipmentDetail();
}

async function runDiagnosis(event) {
  event.preventDefault();
  const evidencePackageId = byId("diagnosis-evidence-package")?.value;
  if (!evidencePackageId) {
    state.diagnosisError = "An evidence package is required before diagnosis.";
    renderShipmentDetail();
    return;
  }

  state.diagnosisError = "";
  byId("app-error").textContent = "";
  try {
    await api(`/api/shipments/${state.selectedShipment.id}/diagnostic-runs`, {
      method: "POST",
      body: JSON.stringify({
        evidencePackageId,
        diagnosisPolicyVersion: "DIAGNOSIS_POLICY_V1"
      })
    });
    await loadSprintThreeViews(state.selectedShipment.id);
  } catch (error) {
    state.diagnosisError = error.message;
  }
  renderShipmentDetail();
}

async function run(action) {
  byId("app-error").textContent = "";
  try {
    await action();
  } catch (error) {
    byId("app-error").textContent = error.message;
  }
}

function showApp() {
  byId("login-screen").classList.add("hidden");
  byId("app-screen").classList.remove("hidden");
  run(loadDashboard);
}

function logout() {
  localStorage.removeItem("coldtrack.token");
  state.token = null;
  state.selectedShipment = null;
  byId("app-screen").classList.add("hidden");
  byId("login-screen").classList.remove("hidden");
}

byId("login-form").addEventListener("submit", async (event) => {
  event.preventDefault();
  byId("login-error").textContent = "";
  try {
    const result = await api("/api/auth/login", {
      method: "POST",
      body: JSON.stringify({ email: byId("login-email").value, password: byId("login-password").value })
    });
    state.token = result.token;
    localStorage.setItem("coldtrack.token", state.token);
    showApp();
  } catch (error) {
    byId("login-error").textContent = error.message;
  }
});

byId("participant-form").addEventListener("submit", async (event) => {
  event.preventDefault();
  await run(async () => {
    await api("/api/participants", {
      method: "POST",
      body: JSON.stringify({ name: byId("participant-name").value, role: byId("participant-role").value })
    });
    event.target.reset();
    await loadDashboard();
  });
});

byId("shipment-form").addEventListener("submit", async (event) => {
  event.preventDefault();
  await run(async () => {
    await api("/api/shipments", {
      method: "POST",
      body: JSON.stringify({
        trackingReference: byId("shipment-reference").value,
        origin: byId("shipment-origin").value,
        destination: byId("shipment-destination").value,
        startingParticipantId: byId("shipment-participant").value
      })
    });
    event.target.reset();
    await loadDashboard();
  });
});

byId("refresh-button").addEventListener("click", () => run(loadDashboard));
byId("logout-button").addEventListener("click", logout);
if (state.token) showApp();
