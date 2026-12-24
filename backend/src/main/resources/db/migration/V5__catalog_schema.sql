-- V5__catalog_schema.sql
-- Phase 6 catalog: categories, products, SKUs/variants, images, pricing and GST classification.

CREATE TABLE IF NOT EXISTS categories (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    parent_id UUID REFERENCES categories(id) ON DELETE RESTRICT,
    name VARCHAR(150) NOT NULL,
    slug VARCHAR(160) NOT NULL,
    description VARCHAR(1000),
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    sort_order INTEGER NOT NULL DEFAULT 0,
    version INTEGER NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    deleted_at TIMESTAMPTZ,
    CONSTRAINT ck_categories_status CHECK (status IN ('ACTIVE', 'INACTIVE', 'ARCHIVED')),
    CONSTRAINT ck_categories_sort_order CHECK (sort_order >= 0),
    CONSTRAINT ck_categories_version CHECK (version >= 0),
    CONSTRAINT ck_categories_slug_format CHECK (slug ~ '^[a-z0-9]+(?:-[a-z0-9]+)*$'),
    CONSTRAINT ck_categories_no_self_parent CHECK (parent_id IS NULL OR parent_id <> id)
);

CREATE UNIQUE INDEX IF NOT EXISTS uq_categories_slug_active ON categories (slug) WHERE deleted_at IS NULL;
CREATE INDEX IF NOT EXISTS idx_categories_parent_sort ON categories (parent_id, sort_order);
CREATE INDEX IF NOT EXISTS idx_categories_status_sort ON categories (status, sort_order);

CREATE TABLE IF NOT EXISTS products (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    category_id UUID NOT NULL REFERENCES categories(id) ON DELETE RESTRICT,
    name VARCHAR(200) NOT NULL,
    slug VARCHAR(220) NOT NULL,
    description TEXT,
    brand VARCHAR(100),
    status VARCHAR(20) NOT NULL DEFAULT 'DRAFT',
    gst_rate NUMERIC(5,2) NOT NULL DEFAULT 0,
    hsn_code VARCHAR(8),
    gst_inclusive BOOLEAN NOT NULL DEFAULT TRUE,
    specifications JSONB NOT NULL DEFAULT '{}'::jsonb,
    created_by UUID REFERENCES users(id) ON DELETE SET NULL,
    updated_by UUID REFERENCES users(id) ON DELETE SET NULL,
    version INTEGER NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    deleted_at TIMESTAMPTZ,
    CONSTRAINT ck_products_status CHECK (status IN ('DRAFT', 'ACTIVE', 'INACTIVE', 'ARCHIVED')),
    CONSTRAINT ck_products_gst_rate CHECK (gst_rate >= 0 AND gst_rate <= 100),
    CONSTRAINT ck_products_hsn_required CHECK (gst_rate = 0 OR (hsn_code IS NOT NULL AND hsn_code ~ '^[0-9]{4,8}$')),
    CONSTRAINT ck_products_hsn_format CHECK (hsn_code IS NULL OR hsn_code ~ '^[0-9]{4,8}$'),
    CONSTRAINT ck_products_slug_format CHECK (slug ~ '^[a-z0-9]+(?:-[a-z0-9]+)*$'),
    CONSTRAINT ck_products_version CHECK (version >= 0)
);

CREATE UNIQUE INDEX IF NOT EXISTS uq_products_slug_active ON products (slug) WHERE deleted_at IS NULL;
CREATE INDEX IF NOT EXISTS idx_products_category_status ON products (category_id, status);
CREATE INDEX IF NOT EXISTS idx_products_status_created_at ON products (status, created_at DESC);

CREATE TABLE IF NOT EXISTS product_variants (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    product_id UUID NOT NULL REFERENCES products(id) ON DELETE RESTRICT,
    sku VARCHAR(64) NOT NULL,
    title VARCHAR(200) NOT NULL,
    attributes JSONB NOT NULL DEFAULT '{}'::jsonb,
    mrp NUMERIC(19,4) NOT NULL,
    selling_price NUMERIC(19,4) NOT NULL,
    currency VARCHAR(3) NOT NULL DEFAULT 'INR',
    status VARCHAR(20) NOT NULL DEFAULT 'DRAFT',
    version INTEGER NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    deleted_at TIMESTAMPTZ,
    CONSTRAINT ck_variants_status CHECK (status IN ('DRAFT', 'ACTIVE', 'INACTIVE', 'ARCHIVED')),
    CONSTRAINT ck_variants_sku_format CHECK (sku ~ '^[A-Z0-9][A-Z0-9._-]{2,63}$'),
    CONSTRAINT ck_variants_mrp_positive CHECK (mrp > 0),
    CONSTRAINT ck_variants_selling_price_positive CHECK (selling_price > 0),
    CONSTRAINT ck_variants_selling_le_mrp CHECK (selling_price <= mrp),
    CONSTRAINT ck_variants_currency CHECK (currency = 'INR'),
    CONSTRAINT ck_variants_version CHECK (version >= 0),
    CONSTRAINT uq_variants_id_product UNIQUE (id, product_id)
);

CREATE UNIQUE INDEX IF NOT EXISTS uq_variants_sku_active ON product_variants (sku) WHERE deleted_at IS NULL;
CREATE INDEX IF NOT EXISTS idx_variants_product_status ON product_variants (product_id, status);
CREATE INDEX IF NOT EXISTS idx_variants_status ON product_variants (status);

CREATE TABLE IF NOT EXISTS product_images (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    product_id UUID NOT NULL REFERENCES products(id) ON DELETE RESTRICT,
    variant_id UUID NULL,
    url VARCHAR(1024) NOT NULL,
    alt_text VARCHAR(255),
    sort_order INTEGER NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT ck_images_sort_order CHECK (sort_order >= 0),
    CONSTRAINT ck_images_url_format CHECK (url ~ '^https?://'),
    CONSTRAINT fk_images_variant_product FOREIGN KEY (variant_id, product_id)
        REFERENCES product_variants (id, product_id) ON DELETE RESTRICT
);

CREATE INDEX IF NOT EXISTS idx_images_product_sort ON product_images (product_id, sort_order);
