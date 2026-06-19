CREATE TABLE identityaccess_tenants (
    tenant_id UUID PRIMARY KEY,
    name VARCHAR(255) NOT NULL,
    status VARCHAR(32) NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT chk_identityaccess_tenant_status CHECK (status IN ('Active', 'Suspended'))
);

CREATE TABLE identityaccess_users (
    user_id UUID PRIMARY KEY,
    tenant_id UUID NOT NULL REFERENCES identityaccess_tenants (tenant_id),
    email VARCHAR(255) NOT NULL UNIQUE,
    password_hash VARCHAR(255) NOT NULL,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL
);

INSERT INTO identityaccess_tenants (tenant_id, name, status, created_at)
VALUES ('00000000-0000-0000-0000-000000000001', 'ColdTrack Demo Hub', 'Active', CURRENT_TIMESTAMP);

-- Local demo credentials: admin@coldtrack.local / coldtrack-demo
INSERT INTO identityaccess_users (user_id, tenant_id, email, password_hash, is_active, created_at)
VALUES (
    '00000000-0000-0000-0000-000000000101',
    '00000000-0000-0000-0000-000000000001',
    'admin@coldtrack.local',
    '$2y$10$yp.8HVZ73XeW2g0W0K74A.qw9v5/vo9JJSFpl.2uD9sXWFsRXYLj.',
    TRUE,
    CURRENT_TIMESTAMP
);
