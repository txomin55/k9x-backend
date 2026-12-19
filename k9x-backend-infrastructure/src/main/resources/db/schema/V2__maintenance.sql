-- Maintenance mode: a single row (id = 1), upserted by the backend. `since` is when it was turned on (epoch ms),
-- NULL when it is off; no row at all also means off.
CREATE TABLE k9x.maintenance
(
    id    INTEGER NOT NULL DEFAULT 1,
    since BIGINT,
    CONSTRAINT maintenance_pkey PRIMARY KEY (id),
    CONSTRAINT maintenance_single_row CHECK (id = 1)
);
