## Pre requisites

1. Have docker installed
2. Have Kind (Kubernetes for docker) installed, only for the Kubernetes option

## Quick start (Docker Compose)

For local development without Kubernetes, and without editing the hosts file:

```bash
docker compose --profile apps up -d --build --wait   # everything; the first build takes a few minutes
./scripts/smoke-test.sh                              # optional: auction -> bid -> payment (needs curl and jq)
```

Open http://localhost:4200. See [BIDFLOW.md](BIDFLOW.md) for ports and test users.

Other useful ways to run it:

```bash
docker compose up -d --wait              # only Postgres, Kafka and Keycloak
docker compose logs -f auction-service   # follow one service
docker compose --profile apps down       # stop (add -v to also erase the data)

# Angular with live reload, using the backend from Docker Compose
docker compose stop frontend
cd frontend && npm install && npm run start:compose
```

`npm start` keeps pointing to the Kubernetes environment (`api.local`).

## Study notes

The [docs/aprendizado](docs/aprendizado/README.md) folder (in Portuguese) explains each change to the platform: the
problem, the options, the choice and an exercise.

## How to run (Kubernetes / Kind)

1. Deploy the stack (it creates the Kind cluster and installs ingress-nginx if they are missing):
   - **Windows (PowerShell):** `.\scripts\windows-deploy\deploy-all.ps1`
   - **Linux/macOS:** `./scripts/linux-deploy/deploy-all.sh`
2. Add these hosts, as administrator, to `C:\Windows\System32\drivers\etc\hosts` (Windows) or `/etc/hosts` (Linux/macOS):

| Host                      |
|---------------------------|
| 127.0.0.1 app.local       |
| 127.0.0.1 api.local       |
| 127.0.0.1 keycloak.local  |
| 127.0.0.1 config.local    |
| 127.0.0.1 conduktor.local |
| 127.0.0.1 k8s.local       |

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
