# Performance Testing (k6)

Scripts live in `performance/`:
- `performance/vehicles-list.js` — target: 50 VUs, 5m, p95 < 500 ms, error rate < 1%
- `performance/dashboard.js` — target: 50 VUs, 5m, p95 < 700 ms, error rate < 1%
- `performance/work-orders.js` — target: 50 VUs, 5m, p95 < 500 ms, error rate < 1%

## How to Run
```bash
# Start full stack
docker compose up -d

# Obtain a JWT access token
export ACCESS_TOKEN=$(curl -s -X POST http://localhost:8080/api/v1/auth/login \
  -H 'Content-Type: application/json' \
  -d '{"email":"your@email.com","password":"YourPassword123!"}' | jq -r '.accessToken')

# Run scripts (requires k6 installed locally or via grafana/k6 Docker image)
k6 run -e BASE_URL=http://localhost:8080/api/v1 -e ACCESS_TOKEN="$ACCESS_TOKEN" performance/vehicles-list.js
k6 run -e BASE_URL=http://localhost:8080/api/v1 -e ACCESS_TOKEN="$ACCESS_TOKEN" performance/dashboard.js
k6 run -e BASE_URL=http://localhost:8080/api/v1 -e ACCESS_TOKEN="$ACCESS_TOKEN" performance/work-orders.js
```

## Actual Execution Status
`k6` is **not installed** in the build machine environment, so no 50-VU / 5-minute load test benchmark numbers are reported here. Targets above are **acceptance criteria only**, not measured results. Run the scripts above against a running stack (or via `docker run --rm -i grafana/k6 run - < performance/vehicles-list.js`) to capture real measurements.
