#!/usr/bin/env bash
set -euo pipefail

# ==============================================================================
# KidsToon Studio — Performance & Load Testing Runner (k6)
# ==============================================================================

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
RESULTS_DIR="${SCRIPT_DIR}/results"
mkdir -p "${RESULTS_DIR}"

API_BASE_URL="${API_BASE_URL:-http://localhost:8080}"
AUTH_TOKEN="${AUTH_TOKEN:-test-mock-bearer-token}"
JOB_ID="${JOB_ID:-00000000-0000-0000-0000-000000000001}"

echo "========================================================================"
echo " KidsToon Studio — Load Test Suite"
echo " Target API: ${API_BASE_URL}"
echo " Timestamp:  $(date -u +"%Y-%m-%dT%H:%M:%SZ")"
echo "========================================================================"

if ! command -v k6 &> /dev/null; then
    echo "k6 command could not be found. Please install k6: https://k6.io/docs/get-started/installation/"
    echo "On Linux:   sudo gpg -k && sudo gpg --no-default-keyring --keyring /usr/share/keyrings/k6-archive-keyring.gpg --keyserver hkp://keyserver.ubuntu.com:80 --recv-keys C5AD17C747E3415A3642D57D77C6C491D6AC1D69"
    echo "On macOS:   brew install k6"
    echo "On Windows: winget install k6 --source winget / choco install k6"
    exit 1
fi

run_test() {
    local name="$1"
    local script="$2"
    local summary_file="${RESULTS_DIR}/${name}-summary.json"

    echo ""
    echo ">>> Running Scenario: ${name} [${script}]..."
    k6 run \
        --env API_BASE_URL="${API_BASE_URL}" \
        --env AUTH_TOKEN="${AUTH_TOKEN}" \
        --env JOB_ID="${JOB_ID}" \
        --summary-export="${summary_file}" \
        "${SCRIPT_DIR}/${script}"

    echo ">>> Completed: ${name}. Summary exported to: ${summary_file}"
}

case "${1:-all}" in
    500-users)
        run_test "500-users" "load-test-500-users.js"
        ;;
    burst)
        run_test "burst-jobs" "load-test-burst-jobs.js"
        ;;
    sse)
        run_test "sse-1000" "load-test-sse-1000.js"
        ;;
    all)
        run_test "500-users" "load-test-500-users.js"
        run_test "burst-jobs" "load-test-burst-jobs.js"
        run_test "sse-1000" "load-test-sse-1000.js"
        ;;
    *)
        echo "Usage: $0 [500-users|burst|sse|all]"
        exit 1
        ;;
esac

echo ""
echo "========================================================================"
echo " All load test runs completed successfully!"
echo " Results available in: ${RESULTS_DIR}"
echo "========================================================================"
