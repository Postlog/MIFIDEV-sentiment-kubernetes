# Анализ тональности текста

Spring Boot API принимает текст и возвращает `positive`, `negative` или `neutral`. Классификатор считает знакомые слова из двух словарей. Поэтому «не хорошо» для него всё ещё положительный ответ.

## Запуск в Minikube

На macOS с Apple Silicon бинарник можно установить в пользовательский каталог.

```bash
curl -fsSL https://storage.googleapis.com/minikube/releases/v1.39.0/minikube-darwin-arm64 -o /tmp/minikube-darwin-arm64
mkdir -p "$HOME/.local/bin"
install -m 0755 /tmp/minikube-darwin-arm64 "$HOME/.local/bin/minikube"
export PATH="$HOME/.local/bin:$PATH"
minikube version
```

В учебном кластере было два узла по 4 CPU. Control plane получил 3900 МБ, worker с мониторингом — 6100 МБ. Команда ниже выделяет по 6100 МБ обоим узлам.

```bash
minikube start -p sf-sentiment --driver=docker --nodes=2 --cpus=4 --memory=6100mb --kubernetes-version=v1.34.1
minikube -p sf-sentiment addons enable ingress
minikube -p sf-sentiment addons enable metrics-server
docker build -t sf-sentiment:1.0 .
minikube -p sf-sentiment image load sf-sentiment:1.0
kubectl --context sf-sentiment apply -f k8s/application.yaml
kubectl --context sf-sentiment -n sentiment rollout status deployment/sentiment
```

Проверить маршрут через Ingress можно так. Вторую команду запустите в другом терминале.

```bash
kubectl --context sf-sentiment -n ingress-nginx port-forward svc/ingress-nginx-controller 18081:80
curl -H 'Host: sentiment.test' 'http://localhost:18081/api/sentiment?text=hello'
# {"sentiment":"positive"}
```

## Мониторинг

```bash
helm repo add prometheus-community https://prometheus-community.github.io/helm-charts
helm repo update prometheus-community
helm --kube-context sf-sentiment upgrade --install monitor prometheus-community/kube-prometheus-stack --version 94.2.0 -n monitoring --create-namespace -f monitoring/values.yaml
kubectl --context sf-sentiment apply -f monitoring/service-monitor.yaml
kubectl --context sf-sentiment -n monitoring create configmap sentiment-dashboard --from-file=sentiment.json=monitoring/dashboard.json --dry-run=client -o yaml | kubectl --context sf-sentiment apply -f -
kubectl --context sf-sentiment -n monitoring label --overwrite configmap sentiment-dashboard grafana_dashboard=1
kubectl --context sf-sentiment -n monitoring port-forward svc/monitor-grafana 13000:80
```

В Grafana на `localhost:13000` откройте **Sentiment API**. На дашборде видны запросы по классам, задержка, CPU и число готовых реплик. На стенде образ занял 90,8 МБ. Под нагрузкой Kubernetes увеличил число реплик с трёх до шести.
