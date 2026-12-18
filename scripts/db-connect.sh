#!/usr/bin/env bash

# Use the database credentials configured in the container.
docker compose exec db sh -c 'psql -U "$POSTGRES_USER" -d "$POSTGRES_DB"'
