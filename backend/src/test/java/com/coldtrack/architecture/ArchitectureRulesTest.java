package com.coldtrack.architecture;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static org.assertj.core.api.Assertions.assertThat;

import com.coldtrack.modules.diagnosis.application.IssueVerdictService;
import com.coldtrack.modules.diagnosis.application.ProcessedEventRepository;
import com.coldtrack.modules.diagnosis.domain.DiagnosticRunRepository;
import com.coldtrack.modules.diagnosis.domain.Verdict;
import com.coldtrack.modules.diagnosis.domain.VerdictRepository;
import com.coldtrack.modules.diagnosis.presentation.messaging.DiagnosticRunCompletedListener;
import com.coldtrack.modules.evidence.domain.EvidencePackageRepository;
import com.coldtrack.modules.observationsinspections.domain.ObservationImportBatchRepository;
import com.coldtrack.modules.observationsinspections.domain.ObservationStreamRepository;
import com.tngtech.archunit.core.domain.Dependency;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaMethod;
import com.tngtech.archunit.core.domain.JavaMethodCall;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.SimpleConditionEvent;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

@AnalyzeClasses(packages = "com.coldtrack", importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureRulesTest {

    private static final String[] FORBIDDEN_DOMAIN_DEPENDENCIES = {
        "org.springframework..",
        "jakarta.persistence..",
        "javax.persistence..",
        "org.hibernate..",
        "java.sql..",
        "javax.sql..",
        "org.springframework.jdbc..",
        "lombok..",
        "com.fasterxml.jackson..",
        "jakarta.servlet..",
        "javax.servlet..",
        "java.net.http..",
        "org.springframework.web.client..",
        "org.springframework.web.reactive.function.client..",
        "okhttp3..",
        "retrofit2..",
        "org.apache.http.."
    };

    private static final Set<String> LOCALIZED_OUTBOX_TABLES = Set.of(
            "networktrust_outbox_events",
            "shipmentcustody_outbox_events",
            "observationsinspections_outbox_events",
            "dataqualitytrust_outbox_events",
            "contractscompliance_outbox_events",
            "evidence_outbox_events",
            "diagnosis_outbox_events");

    private static final Map<String, String> MODULE_OUTBOX_IMPLEMENTATIONS = Map.of(
            "com.coldtrack.modules.networktrust.infrastructure.JdbcParticipantOutbox",
            "networktrust_outbox_events",
            "com.coldtrack.modules.shipmentcustody.infrastructure.JdbcShipmentOutbox",
            "shipmentcustody_outbox_events",
            "com.coldtrack.modules.observationsinspections.infrastructure.JdbcObservationsInspectionsOutbox",
            "observationsinspections_outbox_events",
            "com.coldtrack.modules.dataqualitytrust.infrastructure.JdbcDataQualityTrustOutbox",
            "dataqualitytrust_outbox_events",
            "com.coldtrack.modules.contractscompliance.infrastructure.JdbcContractsComplianceOutbox",
            "contractscompliance_outbox_events",
            "com.coldtrack.modules.evidence.infrastructure.JdbcEvidenceOutbox",
            "evidence_outbox_events",
            "com.coldtrack.modules.diagnosis.infrastructure.JdbcDiagnosisOutbox",
            "diagnosis_outbox_events");

    @ArchTest
    static final ArchRule domain_must_remain_framework_free = noClasses()
            .that()
            .resideInAPackage("..domain..")
            .should()
            .dependOnClassesThat()
            .resideInAnyPackage(FORBIDDEN_DOMAIN_DEPENDENCIES);

    @ArchTest
    static final ArchRule sprint_two_domain_must_remain_framework_free = noClasses()
            .that()
            .resideInAnyPackage(
                    "com.coldtrack.modules.observationsinspections.domain..",
                    "com.coldtrack.modules.dataqualitytrust.domain..")
            .should()
            .dependOnClassesThat()
            .resideInAnyPackage(FORBIDDEN_DOMAIN_DEPENDENCIES);

    @ArchTest
    static final ArchRule sprint_three_domain_must_remain_framework_free = noClasses()
            .that()
            .resideInAnyPackage(
                    "com.coldtrack.modules.contractscompliance.domain..",
                    "com.coldtrack.modules.evidence.domain..",
                    "com.coldtrack.modules.diagnosis.domain..")
            .should()
            .dependOnClassesThat()
            .resideInAnyPackage(FORBIDDEN_DOMAIN_DEPENDENCIES);

    @ArchTest
    static final ArchRule domain_must_not_depend_on_outer_layers = noClasses()
            .that()
            .resideInAPackage("com.coldtrack.modules..domain..")
            .should()
            .dependOnClassesThat()
            .resideInAnyPackage(
                    "com.coldtrack.modules..application..",
                    "com.coldtrack.modules..presentation..",
                    "com.coldtrack.modules..infrastructure..");

    @ArchTest
    static final ArchRule application_must_not_depend_on_presentation_or_infrastructure = noClasses()
            .that()
            .resideInAPackage("com.coldtrack.modules..application..")
            .should()
            .dependOnClassesThat()
            .resideInAnyPackage(
                    "com.coldtrack.modules..presentation..",
                    "com.coldtrack.modules..infrastructure..");

    @ArchTest
    static final ArchRule presentation_must_not_depend_on_infrastructure = noClasses()
            .that()
            .resideInAPackage("com.coldtrack.modules..presentation..")
            .should()
            .dependOnClassesThat()
            .resideInAPackage("com.coldtrack.modules..infrastructure..");

    @ArchTest
    static final ArchRule infrastructure_must_not_depend_on_presentation = noClasses()
            .that()
            .resideInAPackage("com.coldtrack.modules..infrastructure..")
            .should()
            .dependOnClassesThat()
            .resideInAPackage("com.coldtrack.modules..presentation..");

    @ArchTest
    static final ArchRule identityaccess_infrastructure_must_remain_private = noClasses()
            .that()
            .resideOutsideOfPackage("com.coldtrack.modules.identityaccess.infrastructure..")
            .should()
            .dependOnClassesThat()
            .resideInAPackage("com.coldtrack.modules.identityaccess.infrastructure..");

    @ArchTest
    static final ArchRule networktrust_infrastructure_must_remain_private = noClasses()
            .that()
            .resideOutsideOfPackage("com.coldtrack.modules.networktrust.infrastructure..")
            .should()
            .dependOnClassesThat()
            .resideInAPackage("com.coldtrack.modules.networktrust.infrastructure..");

    @ArchTest
    static final ArchRule shipmentcustody_infrastructure_must_remain_private = noClasses()
            .that()
            .resideOutsideOfPackage("com.coldtrack.modules.shipmentcustody.infrastructure..")
            .should()
            .dependOnClassesThat()
            .resideInAPackage("com.coldtrack.modules.shipmentcustody.infrastructure..");

    @ArchTest
    static final ArchRule observationsinspections_infrastructure_must_remain_private = noClasses()
            .that()
            .resideOutsideOfPackage("com.coldtrack.modules.observationsinspections.infrastructure..")
            .should()
            .dependOnClassesThat()
            .resideInAPackage("com.coldtrack.modules.observationsinspections.infrastructure..");

    @ArchTest
    static final ArchRule dataqualitytrust_infrastructure_must_remain_private = noClasses()
            .that()
            .resideOutsideOfPackage("com.coldtrack.modules.dataqualitytrust.infrastructure..")
            .should()
            .dependOnClassesThat()
            .resideInAPackage("com.coldtrack.modules.dataqualitytrust.infrastructure..");

    @ArchTest
    static final ArchRule contractscompliance_infrastructure_must_remain_private = noClasses()
            .that()
            .resideOutsideOfPackage("com.coldtrack.modules.contractscompliance.infrastructure..")
            .should()
            .dependOnClassesThat()
            .resideInAPackage("com.coldtrack.modules.contractscompliance.infrastructure..");

    @ArchTest
    static final ArchRule evidence_infrastructure_must_remain_private = noClasses()
            .that()
            .resideOutsideOfPackage("com.coldtrack.modules.evidence.infrastructure..")
            .should()
            .dependOnClassesThat()
            .resideInAPackage("com.coldtrack.modules.evidence.infrastructure..");

    @ArchTest
    static final ArchRule diagnosis_infrastructure_must_remain_private = noClasses()
            .that()
            .resideOutsideOfPackage("com.coldtrack.modules.diagnosis.infrastructure..")
            .should()
            .dependOnClassesThat()
            .resideInAPackage("com.coldtrack.modules.diagnosis.infrastructure..");

    @ArchTest
    static final ArchRule module_infrastructure_must_remain_private = classes()
            .that()
            .resideInAPackage("com.coldtrack.modules..")
            .should(notAccessModuleInfrastructureOutsideItsAdapter());

    @ArchTest
    static final ArchRule cross_module_dependencies_must_use_shared_contracts = classes()
            .that()
            .resideInAPackage("com.coldtrack.modules..")
            .should(notDependOnAnotherModule());

    @ArchTest
    static final ArchRule observationsinspections_must_not_depend_on_shipmentcustody_internals = noClasses()
            .that()
            .resideInAPackage("com.coldtrack.modules.observationsinspections..")
            .should()
            .dependOnClassesThat()
            .resideInAnyPackage(
                    "com.coldtrack.modules.shipmentcustody..",
                    "com.coldtrack.modules.dataqualitytrust..");

    @ArchTest
    static final ArchRule dataqualitytrust_must_not_depend_on_observationsinspections_internals = noClasses()
            .that()
            .resideInAPackage("com.coldtrack.modules.dataqualitytrust..")
            .should()
            .dependOnClassesThat()
            .resideInAPackage("com.coldtrack.modules.observationsinspections..");

    @ArchTest
    static final ArchRule sprint_two_presentation_must_not_depend_on_infrastructure = noClasses()
            .that()
            .resideInAnyPackage(
                    "com.coldtrack.modules.observationsinspections.presentation..",
                    "com.coldtrack.modules.dataqualitytrust.presentation..")
            .should()
            .dependOnClassesThat()
            .resideInAnyPackage(
                    "com.coldtrack.modules.observationsinspections.infrastructure..",
                    "com.coldtrack.modules.dataqualitytrust.infrastructure..");

    @ArchTest
    static final ArchRule diagnosis_domain_must_not_use_infrastructure_side_effects = classes()
            .that()
            .resideInAPackage("com.coldtrack.modules.diagnosis.domain..")
            .should(notDependOnDiagnosisSideEffectApis());

    @ArchTest
    static void append_only_repositories_expose_append_and_read_only(JavaClasses classes) {
        assertAppendAndReadOnly(classes.get(ObservationStreamRepository.class));
        assertAppendAndReadOnly(classes.get(ObservationImportBatchRepository.class));
        assertAppendAndReadOnly(classes.get(EvidencePackageRepository.class));
        assertAppendAndReadOnly(classes.get(DiagnosticRunRepository.class));
        assertAppendAndReadOnly(classes.get(VerdictRepository.class));
    }

    @ArchTest
    static void module_outbox_tables_are_localized(JavaClasses classes) {
        MODULE_OUTBOX_IMPLEMENTATIONS.forEach((className, expectedTable) -> {
            String source = sourceOf(className);
            assertThat(quotedOutboxTables(source))
                    .as(className + " must append only to its local outbox table")
                    .containsExactly(expectedTable);
        });

        assertThat(quotedOutboxTables(sourceOf("com.coldtrack.platform.outbox.JdbcOutboxAppender")))
                .as("JdbcOutboxAppender must accept only localized module outbox tables")
                .containsExactlyInAnyOrderElementsOf(LOCALIZED_OUTBOX_TABLES);

        Set<String> relayedTables = new LinkedHashSet<>(LOCALIZED_OUTBOX_TABLES);
        relayedTables.add("platform_outbox_events");
        assertThat(quotedOutboxTables(sourceOf("com.coldtrack.platform.outbox.OutboxRelayScheduler")))
                .as("Outbox relay may read platform outbox plus localized module outboxes only")
                .containsExactlyInAnyOrderElementsOf(relayedTables);
    }

    @ArchTest
    static void diagnosis_domain_uses_no_clock_random_http_ai_or_external_service_calls(JavaClasses classes) {
        Map<String, String> forbiddenSnippets = Map.ofEntries(
                Map.entry("Instant.now(", "system clock access"),
                Map.entry("LocalDate.now(", "system clock access"),
                Map.entry("LocalDateTime.now(", "system clock access"),
                Map.entry("OffsetDateTime.now(", "system clock access"),
                Map.entry("ZonedDateTime.now(", "system clock access"),
                Map.entry("Clock.system", "system clock access"),
                Map.entry("Clock.tick", "system clock access"),
                Map.entry("UUID.randomUUID(", "random UUID generation"),
                Map.entry("new Random(", "random generation"),
                Map.entry("ThreadLocalRandom.", "random generation"),
                Map.entry("new SecureRandom(", "secure random generation"),
                Map.entry("HttpClient.newHttpClient(", "HTTP client access"),
                Map.entry("RestTemplate", "HTTP client access"),
                Map.entry("WebClient", "HTTP client access"),
                Map.entry("OpenAI", "AI library access"),
                Map.entry("LangChain", "AI library access"),
                Map.entry("Bedrock", "external AI service access"));

        javaSources(mainSourceRoot().resolve("com/coldtrack/modules/diagnosis/domain"))
                .forEach(source -> assertForbiddenSnippetsAbsent(source, forbiddenSnippets));
    }

    @ArchTest
    static void verdict_issuance_must_go_through_processed_diagnostic_run_completed_flow(JavaClasses classes) {
        JavaClass issueVerdictService = classes.get(IssueVerdictService.class);
        JavaClass diagnosticRunCompletedListener = classes.get(DiagnosticRunCompletedListener.class);

        assertThat(issueVerdictService.tryGetMethod(
                        "issueVerdict",
                        IssueVerdictService.DiagnosticRunCompletedCommand.class))
                .as("verdict issuance entrypoint must accept DiagnosticRunCompletedCommand")
                .isPresent();

        assertThat(issueVerdictService.getDirectDependenciesFromSelf())
                .extracting(dependency -> dependency.getTargetClass().getFullName())
                .contains(
                        ProcessedEventRepository.class.getName(),
                        DiagnosticRunRepository.class.getName(),
                        VerdictRepository.class.getName());

        assertThat(issueVerdictService.getMethodCallsFromSelf())
                .as("IssueVerdictService must claim DiagnosticRunCompleted events before issuing verdicts")
                .anySatisfy(call -> {
                    assertThat(call.getTargetOwner().isEquivalentTo(ProcessedEventRepository.class)).isTrue();
                    assertThat(call.getTarget().getName()).isEqualTo("claim");
                });

        assertThat(diagnosticRunCompletedListener.getMethodCallsFromSelf())
                .as("DiagnosticRunCompletedListener must be the presentation flow into verdict issuance")
                .anySatisfy(call -> {
                    assertThat(call.getTargetOwner().isEquivalentTo(IssueVerdictService.class)).isTrue();
                    assertThat(call.getTarget().getName()).isEqualTo("issueVerdict");
                });

        classes.stream()
                .flatMap(javaClass -> javaClass.getMethodCallsFromSelf().stream())
                .filter(ArchitectureRulesTest::isVerdictIssuanceCall)
                .forEach(call -> assertThat(call.getOriginOwner().isEquivalentTo(IssueVerdictService.class))
                        .as(call.getDescription() + " must originate in IssueVerdictService")
                        .isTrue());
    }

    private static void assertAppendAndReadOnly(JavaClass repositoryClass) {
        assertThat(repositoryClass.getMethods())
                .extracting(JavaMethod::getName)
                .allSatisfy(name -> assertThat(name)
                        .as(repositoryClass.getSimpleName() + "." + name)
                        .matches("append.*|read.*"));
    }

    private static ArchCondition<JavaClass> notAccessModuleInfrastructureOutsideItsAdapter() {
        return new ArchCondition<>("not access module infrastructure outside its adapter") {
            @Override
            public void check(JavaClass item, ConditionEvents events) {
                for (Dependency dependency : item.getDirectDependenciesFromSelf()) {
                    JavaClass targetClass = dependency.getTargetClass();
                    if (!targetClass.getPackageName().contains(".infrastructure")) {
                        continue;
                    }

                    Optional<String> sourceModule = moduleName(item);
                    Optional<String> targetModule = moduleName(targetClass);
                    if (sourceModule.isEmpty() || targetModule.isEmpty()) {
                        continue;
                    }

                    boolean sameModule = sourceModule.get().equals(targetModule.get());
                    boolean sourceIsInfrastructure = item.getPackageName()
                            .startsWith("com.coldtrack.modules." + sourceModule.get() + ".infrastructure");
                    if (!sameModule || !sourceIsInfrastructure) {
                        events.add(SimpleConditionEvent.violated(
                                item,
                                dependency.getDescription()
                                        + " violates private module infrastructure boundaries"));
                    }
                }
            }
        };
    }

    private static ArchCondition<JavaClass> notDependOnAnotherModule() {
        return new ArchCondition<>("not depend on another module directly") {
            @Override
            public void check(JavaClass item, ConditionEvents events) {
                Optional<String> sourceModule = moduleName(item);
                if (sourceModule.isEmpty()) {
                    return;
                }

                for (Dependency dependency : item.getDirectDependenciesFromSelf()) {
                    Optional<String> targetModule = moduleName(dependency.getTargetClass());
                    if (targetModule.isPresent() && !sourceModule.get().equals(targetModule.get())) {
                        events.add(SimpleConditionEvent.violated(
                                item,
                                dependency.getDescription()
                                        + " bypasses shared/contracts for cross-module access"));
                    }
                }
            }
        };
    }

    private static ArchCondition<JavaClass> notDependOnDiagnosisSideEffectApis() {
        return new ArchCondition<>("not depend on repositories, clocks, random APIs, HTTP clients, AI libraries, or external services") {
            private final Set<String> forbiddenTypes = Set.of(
                    "java.time.Clock",
                    "java.util.Random",
                    "java.util.concurrent.ThreadLocalRandom",
                    "java.security.SecureRandom",
                    "java.net.http.HttpClient");

            private final List<String> forbiddenPackagePrefixes = List.of(
                    "okhttp3.",
                    "retrofit2.",
                    "org.apache.http.",
                    "org.springframework.web.client.",
                    "org.springframework.web.reactive.function.client.",
                    "com.openai.",
                    "com.theokanning.openai.",
                    "dev.langchain4j.",
                    "org.langchain4j.",
                    "org.springframework.ai.",
                    "software.amazon.awssdk.services.bedrock.",
                    "com.azure.ai.",
                    "com.google.cloud.vertexai.");

            @Override
            public void check(JavaClass item, ConditionEvents events) {
                if (isDiagnosisPort(item)) {
                    return;
                }

                for (Dependency dependency : item.getDirectDependenciesFromSelf()) {
                    JavaClass target = dependency.getTargetClass();
                    boolean forbiddenRepositoryDependency = target.getSimpleName().endsWith("Repository")
                            || target.getSimpleName().endsWith("Outbox");
                    boolean forbiddenType = forbiddenTypes.contains(target.getFullName());
                    boolean forbiddenPackage = forbiddenPackagePrefixes.stream()
                            .anyMatch(prefix -> target.getPackageName().startsWith(prefix));

                    if (forbiddenRepositoryDependency || forbiddenType || forbiddenPackage) {
                        events.add(SimpleConditionEvent.violated(
                                item,
                                dependency.getDescription()
                                        + " violates diagnosis domain isolation"));
                    }
                }
            }
        };
    }

    private static boolean isDiagnosisPort(JavaClass item) {
        return item.getPackageName().equals("com.coldtrack.modules.diagnosis.domain")
                && (item.getSimpleName().endsWith("Repository") || item.getSimpleName().endsWith("Outbox"));
    }

    private static boolean isVerdictIssuanceCall(JavaMethodCall call) {
        return (call.getTargetOwner().isEquivalentTo(Verdict.class)
                        && call.getTarget().getName().equals("issueFrom"))
                || (call.getTargetOwner().isEquivalentTo(VerdictRepository.class)
                        && call.getTarget().getName().equals("append"));
    }

    private static Optional<String> moduleName(JavaClass javaClass) {
        String packageName = javaClass.getPackageName();
        String prefix = "com.coldtrack.modules.";
        if (!packageName.startsWith(prefix)) {
            return Optional.empty();
        }
        String remainder = packageName.substring(prefix.length());
        int dotIndex = remainder.indexOf('.');
        if (dotIndex < 0) {
            return Optional.empty();
        }
        return Optional.of(remainder.substring(0, dotIndex));
    }

    private static String sourceOf(String className) {
        Path sourcePath = mainSourceRoot().resolve(className.replace('.', '/') + ".java");
        try {
            return Files.readString(sourcePath);
        } catch (IOException exception) {
            throw new AssertionError("Could not read source for " + className + " at " + sourcePath, exception);
        }
    }

    private static Path mainSourceRoot() {
        Path currentDirectory = Path.of("").toAbsolutePath();
        Path backendSourceRoot = currentDirectory.resolve("src/main/java");
        if (Files.isDirectory(backendSourceRoot)) {
            return backendSourceRoot;
        }
        Path repositorySourceRoot = currentDirectory.resolve("backend/src/main/java");
        if (Files.isDirectory(repositorySourceRoot)) {
            return repositorySourceRoot;
        }
        throw new AssertionError("Could not locate backend main source root from " + currentDirectory);
    }

    private static Set<String> quotedOutboxTables(String source) {
        Matcher matcher = Pattern.compile("\"([a-z]+_outbox_events)\"").matcher(source);
        Set<String> tables = new TreeSet<>();
        while (matcher.find()) {
            tables.add(matcher.group(1));
        }
        return tables;
    }

    private static List<Path> javaSources(Path root) {
        try (Stream<Path> paths = Files.walk(root)) {
            return paths.filter(path -> path.toString().endsWith(".java")).toList();
        } catch (IOException exception) {
            throw new AssertionError("Could not scan Java sources under " + root, exception);
        }
    }

    private static void assertForbiddenSnippetsAbsent(Path source, Map<String, String> forbiddenSnippets) {
        String content;
        try {
            content = Files.readString(source);
        } catch (IOException exception) {
            throw new AssertionError("Could not read " + source, exception);
        }

        forbiddenSnippets.forEach((snippet, reason) -> assertThat(content)
                .as(source + " must not use " + reason)
                .doesNotContain(snippet));
    }
}
