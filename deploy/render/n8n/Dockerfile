# =============================================================================
# Ferretería V&M — n8n para Render Free + Neon PostgreSQL (SSL)
# Mapea PORT dinámico de Render a N8N_PORT y acota memoria para 512 MB RAM.
# =============================================================================
FROM docker.n8n.io/n8nio/n8n:latest

ENV NODE_OPTIONS="--max-old-space-size=384" \
    DB_TYPE=postgresdb \
    DB_POSTGRESDB_SSL_ENABLED=true \
    DB_POSTGRESDB_SSL_REJECT_UNAUTHORIZED=false \
    N8N_DIAGNOSTICS_ENABLED=false \
    N8N_PERSONALIZATION_ENABLED=false \
    N8N_LISTEN_ADDRESS=0.0.0.0

USER node

ENTRYPOINT ["sh", "-c", "export N8N_PORT=${PORT:-5678}; exec n8n start"]
