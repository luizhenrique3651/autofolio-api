-- Lote de segurança de tokens (backlog 1, 2, 5, 6).

-- 1) Refresh token passa a ser guardado como hash SHA-256 (hex, 64 chars); o token cru só existe
--    com o cliente. Os tokens atuais estavam em texto puro e são invalidados (todo usuário faz novo
--    login uma vez), em vez de convertidos: o valor em claro ficou exposto no banco até aqui.
DELETE FROM refresh_tokens;
ALTER TABLE refresh_tokens RENAME COLUMN token TO token_hash;

-- 2) Momento da última troca/redefinição de senha: o validador do JWT recusa access token emitido
--    antes dele. NULL = senha nunca alterada desde o cadastro (nenhum token é recusado por isso).
ALTER TABLE users ADD COLUMN password_changed_at TIMESTAMP WITH TIME ZONE;

-- 5) No máximo um token de redefinição pendente (não usado) por usuário. Antes de criar o índice,
--    mantém pendente só o mais recente de cada usuário.
UPDATE password_reset_tokens t SET used = TRUE
WHERE t.used = FALSE AND EXISTS (
    SELECT 1 FROM password_reset_tokens n
    WHERE n.user_id = t.user_id AND n.used = FALSE
      AND (n.created_at, n.id) > (t.created_at, t.id));
CREATE UNIQUE INDEX uq_password_reset_tokens_pending_user
    ON password_reset_tokens(user_id) WHERE used = FALSE;

-- 6) Limpeza agendada de tokens expirados em lote: o filtro é por expires_at.
CREATE INDEX idx_refresh_tokens_expires_at ON refresh_tokens(expires_at);
CREATE INDEX idx_password_reset_tokens_expires_at ON password_reset_tokens(expires_at);
