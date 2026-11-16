-- AF-017: suporte à listagem paginada do vendedor e ao soft delete da AF-018.
-- Status nunca é nulo (a V1 só tinha DEFAULT); linhas sem status, se existirem, viram DRAFT.
UPDATE vehicles SET status = 'DRAFT' WHERE status IS NULL;
ALTER TABLE vehicles ALTER COLUMN status SET NOT NULL;

-- Soft delete: veículo removido fica com deleted_at preenchido e some das listagens
ALTER TABLE vehicles ADD COLUMN deleted_at TIMESTAMP WITH TIME ZONE;

-- Listagem do vendedor: filtro por dono (+ status) ordenada por data de cadastro; parcial para
-- cobrir só os veículos ativos (deleted_at IS NULL)
CREATE INDEX idx_vehicles_user_status_created
    ON vehicles (user_id, status, created_at DESC) WHERE deleted_at IS NULL;
