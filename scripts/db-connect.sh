#!/usr/bin/env bash

# Connect to PostgreSQL inside the docker image
docker compose exec postgres psql -U puscik -d stock_notifier-db
