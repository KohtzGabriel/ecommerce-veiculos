ALTER TABLE usuario ADD COLUMN IF NOT EXISTS keycloak_id varchar(255);
CREATE UNIQUE INDEX IF NOT EXISTS uk_usuario_keycloak_id ON usuario (keycloak_id);

-- As contas legadas ficam desvinculadas até um provisionamento explícito.
-- A coluna existente não é mapeada pela aplicação e pode ser arquivada antes da retirada.
DO $migration$
BEGIN
    IF EXISTS (
        SELECT 1 FROM information_schema.columns
        WHERE table_schema = current_schema() AND table_name = 'usuario' AND column_name = 'senha'
    ) THEN
        ALTER TABLE usuario ALTER COLUMN senha DROP NOT NULL;
    END IF;
END
$migration$;
