-- Backlog #10: índices que só duplicam outros e custam escrita sem ajudar nenhuma leitura.
-- users.email e users.slug já têm índice próprio pela constraint UNIQUE da V1.
DROP INDEX IF EXISTS idx_users_email;
DROP INDEX IF EXISTS idx_users_slug;
-- A listagem usa idx_vehicles_user_status_created (V7, prefixo user_id). Ele é parcial
-- (deleted_at IS NULL): não serve à checagem da FK fk_vehicle_user num DELETE de usuário (varre
-- vehicles); sem hard delete de usuário hoje, o custo é aceito (backlog).
DROP INDEX IF EXISTS idx_vehicles_user_id;
