#!/usr/bin/env bash
set -euo pipefail

# Cloud Run deployment script for ArrowFlow Ktor backend.
# Requires gcloud CLI authenticated against the target GCP project and Secret Manager entries:
#   - arrowflow-daily-salt
#   - arrowflow-db-user
#   - arrowflow-db-password
#   - arrowflow-db-url (Cloud SQL JDBC URL)
#   - arrowflow-redis-url (Memorystore Redis URL, e.g. redis://10.x.x.x:6379)

PROJECT_ID="${GCP_PROJECT_ID:?Set GCP_PROJECT_ID}"
REGION="${GCP_REGION:-asia-south1}"
SERVICE_NAME="${CLOUD_RUN_SERVICE:-arrowflow-api}"
AR_REPO="${ARTIFACT_REGISTRY_REPO:-arrowflow}"
IMAGE_TAG="${IMAGE_TAG:-$(git rev-parse --short HEAD 2>/dev/null || date -u +%Y%m%d%H%M%S)}"
IMAGE_URI="${REGION}-docker.pkg.dev/${PROJECT_ID}/${AR_REPO}/${SERVICE_NAME}:${IMAGE_TAG}"
VPC_CONNECTOR="${VPC_CONNECTOR:-projects/${PROJECT_ID}/locations/${REGION}/connectors/arrowflow-vpc}"
CLOUD_SQL_INSTANCE="${CLOUD_SQL_INSTANCE:-${PROJECT_ID}:${REGION}:arrowflow-pg}"
SERVICE_ACCOUNT="${CLOUD_RUN_SA:-arrowflow-api@${PROJECT_ID}.iam.gserviceaccount.com}"

MIN_INSTANCES="${MIN_INSTANCES:-0}"
MAX_INSTANCES="${MAX_INSTANCES:-10}"
CONCURRENCY="${CONCURRENCY:-80}"

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "${SCRIPT_DIR}/../.." && pwd)"

echo "Building ${IMAGE_URI} from ${REPO_ROOT}..."
gcloud builds submit "${REPO_ROOT}" \
  --project="${PROJECT_ID}" \
  --tag="${IMAGE_URI}" \
  --file="server/Dockerfile"

echo "Deploying ${SERVICE_NAME} to Cloud Run (${REGION})..."
gcloud run deploy "${SERVICE_NAME}" \
  --project="${PROJECT_ID}" \
  --region="${REGION}" \
  --image="${IMAGE_URI}" \
  --platform=managed \
  --port=8080 \
  --cpu=1 \
  --memory=512Mi \
  --concurrency="${CONCURRENCY}" \
  --min-instances="${MIN_INSTANCES}" \
  --max-instances="${MAX_INSTANCES}" \
  --service-account="${SERVICE_ACCOUNT}" \
  --vpc-connector="${VPC_CONNECTOR}" \
  --add-cloudsql-instances="${CLOUD_SQL_INSTANCE}" \
  --allow-unauthenticated \
  --set-env-vars="ARROWFLOW_AUTH_MODE=firebase,ARROWFLOW_INTEGRITY_MODE=prod,ARROWFLOW_BILLING_MODE=prod,ARROWFLOW_APPCHECK_ENFORCE=true,FIREBASE_PROJECT_ID=${PROJECT_ID},ARROWFLOW_PACKAGE_NAME=com.arrowflow.app" \
  --set-secrets="ARROWFLOW_DAILY_SALT=arrowflow-daily-salt:latest,DATABASE_URL=arrowflow-db-url:latest,DATABASE_USER=arrowflow-db-user:latest,DATABASE_PASSWORD=arrowflow-db-password:latest,REDIS_URL=arrowflow-redis-url:latest"

echo "Deployment complete. Verify readiness:"
SERVICE_URL="$(gcloud run services describe "${SERVICE_NAME}" --project="${PROJECT_ID}" --region="${REGION}" --format='value(status.url)')"
curl -fsS "${SERVICE_URL}/health"
echo
curl -fsS "${SERVICE_URL}/ready"
echo
