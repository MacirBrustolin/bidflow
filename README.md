BidFlow runs on a local Kubernetes cluster created with [Kind](https://kind.sigs.k8s.io). Docker Compose is available as
a lighter alternative.

## Pre requisites

1. Docker, with at least 4 CPUs and 8 GB of memory
2. [Kind](https://kind.sigs.k8s.io/docs/user/quick-start/#installation) and
   [kubectl](https://kubernetes.io/docs/tasks/tools/)
3. Helm (the deploy script installs it if it is missing)

## How to run (Kubernetes / Kind)

1. Add these hosts, as administrator, to `C:\Windows\System32\drivers\etc\hosts` (Windows) or `/etc/hosts` (Linux/macOS):

| Host                      |
|---------------------------|
| 127.0.0.1 app.local       |
| 127.0.0.1 api.local       |
| 127.0.0.1 keycloak.local  |
| 127.0.0.1 config.local    |
| 127.0.0.1 conduktor.local |
| 127.0.0.1 k8s.local       |
| 127.0.0.1 grafana.local   |
| 127.0.0.1 prometheus.local |

2. Deploy everything. The script creates the cluster if it does not exist, and the first run takes several minutes:
   - **Windows (PowerShell):** `.\scripts\windows-deploy\deploy-all.ps1`
   - **Linux/macOS:** `./scripts/linux-deploy/deploy-all.sh`

3. Open http://app.local. See [BIDFLOW.md](BIDFLOW.md) for the other addresses and the test users.

4. Optional: `./k8s/monitoring/deploy.sh` (or `.\k8s\monitoring\deploy.ps1`) installs Prometheus and Grafana, with a BidFlow dashboard.

5. Optional: `./scripts/smoke-test.sh` goes from login to a paid order (needs bash, curl and jq).

### Day to day

After changing the code of one service, update only that service:

- **Windows (PowerShell):** `.\scripts\windows-deploy\redeploy.ps1 bid-service`
- **Linux/macOS:** `./scripts/linux-deploy/redeploy.sh bid-service`

For the frontend with live reload, using the backend in the cluster: `cd frontend && npm install && npm start`.

To delete the cluster and all its data, run `cleanup.sh` or `cleanup.ps1`, in the same folders.

## Alternative: Docker Compose

Starts faster and does not need the hosts file, but has no Kubernetes to study:

```bash
docker compose --profile apps up -d --build --wait   # everything, at http://localhost:4200
docker compose up -d --wait                          # only Postgres, Kafka and Keycloak
docker compose --profile apps down                   # stop (add -v to also erase the data)
BASE_URL=http://localhost:4200 ./scripts/smoke-test.sh
```

For the frontend with live reload, using the Compose backend: `docker compose stop frontend`, then
`cd frontend && npm run start:compose`.

## Study notes

The [docs/aprendizado](docs/aprendizado/README.md) folder (in Portuguese) explains each change to the platform: the
problem, the options, the choice and an exercise.

## Ports used by the services (Kubernetes)

| Service           | port | targetPort | namespace |
|-------------------|------|------------|-----------|
| api-gateway       | 8085 | 8085       | bidflow   |
| config-server     | 8888 | 8888       | bidflow   |
| Keycloak          | 8080 | 8080       | bidflow   |
| Postgres          | 5432 | 5432       | bidflow   |
| Conduktor Console | 8080 | 8080       | kafka     |

## Useful commands

- kubectl apply -f "k8s/keycloak/deployment.yaml"
- kubectl rollout restart deployment keycloak -n bidflow

- kubectl apply
  -f https://raw.githubusercontent.com/kubernetes/ingress-nginx/main/deploy/static/provider/kind/deploy.yaml
- kubectl get pods -n ingress-nginx
- kind delete cluster --name bidflow

- make the database accessible: kubectl port-forward svc/postgres 5432:5432 -n bidflow
- make kafka accessible: kubectl -n kafka port-forward svc/kafka-cluster-kafka-bootstrap 9092:9092

- kubectl get ns
- kubectl get nodes
- kubectl get pods -n bidflow
- kubectl get svc -n bidflow
- kubectl create token headlamp-admin -n kube-system

- sudo lsof -i :80
- sudo systemctl stop apache2
