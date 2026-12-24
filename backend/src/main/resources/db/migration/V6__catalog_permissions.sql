-- V6__catalog_permissions.sql
-- Phase 6 catalog RBAC permissions (least privilege: SUPER_ADMIN and ADMIN_OPS only).

INSERT INTO permissions (id, code, description) VALUES
    (gen_random_uuid(), 'catalog:read', 'View internal catalog including drafts and inactive records'),
    (gen_random_uuid(), 'catalog:write', 'Create and update categories, products, variants, images and pricing'),
    (gen_random_uuid(), 'catalog:publish', 'Change catalog status to active, inactive or archived'),
    (gen_random_uuid(), 'catalog:delete', 'Soft-delete/archive catalog records')
ON CONFLICT (code) DO NOTHING;

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r JOIN permissions p
    ON p.code IN ('catalog:read', 'catalog:write', 'catalog:publish', 'catalog:delete')
WHERE r.code IN ('SUPER_ADMIN', 'ADMIN_OPS')
ON CONFLICT DO NOTHING;
