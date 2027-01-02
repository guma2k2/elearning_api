#!/usr/bin/env bash
# Run once, after the first start, when the API has created its tables: bash first-start.sh
# Creates the first admin, and the one index that the API does not create itself.
set -euo pipefail
cd "$(dirname "$0")"

read -rp "Admin email: " ADMIN_EMAIL
read -rsp "Admin password (at most 72 characters): " ADMIN_PASSWORD
echo
export ADMIN_EMAIL ADMIN_PASSWORD

# shellcheck disable=SC2016
docker compose exec -T -e ADMIN_EMAIL -e ADMIN_PASSWORD postgres \
  sh -c 'psql -q -v ON_ERROR_STOP=1 --single-transaction -U "$POSTGRES_USER" -d elearning' <<'SQL'
\getenv admin_email ADMIN_EMAIL
\getenv admin_password ADMIN_PASSWORD

CREATE INDEX IF NOT EXISTS idx_instructor_earning_unpaid
    ON public.instructor_earning (instructor_id, earned_at) WHERE payout_id IS NULL;

CREATE EXTENSION IF NOT EXISTS pgcrypto;

-- The login fails without a date of birth. Change it and the name on the profile page.
INSERT INTO public."user"
    (created_at, updated_at, active, date_of_birth, email, first_name, last_name, gender, language, role, password)
VALUES
    (now(), now(), true, '1990-01-01', :'admin_email', 'Site', 'Admin', 'MALE', 'en', 'ROLE_ADMIN',
     crypt(:'admin_password', gen_salt('bf', 10)));
SQL
echo "Created the admin $ADMIN_EMAIL"
