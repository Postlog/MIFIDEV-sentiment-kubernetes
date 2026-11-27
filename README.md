# Анализ тональности в Kubernetes

Spring Boot принимает короткий текст на русском или английском. Каждое слово из двух небольших словарей меняет оценку на +1 или −1. Знак суммы определяет ответ: positive, negative или neutral. Это базовый вариант модели из задания. Например, для фразы «не хорошо» сервис вернёт positive: правила не учитывают отрицания и контекст.

## Запуск

Нужны Docker, Minikube, kubectl и Helm 3. Команды используют отдельный профиль. Объём памяти задаётся на узел.

```bash
minikube start -p sf-sentiment --nodes=2 --driver=docker --cpus=4 --memory=3900mb --kubernetes-version=v1.34.1
minikube -p sf-sentiment addons enable metrics-server
minikube -p sf-sentiment addons enable ingress

docker build -t sf-sentiment:1.0 .
minikube -p sf-sentiment image load sf-sentiment:1.0
kubectl --context sf-sentiment apply -f k8s/application.yaml
kubectl --context sf-sentiment -n sentiment rollout status deployment/sentiment
```

Чтобы обратиться к Service с компьютера, откройте туннель в отдельном терминале.

```bash
kubectl --context sf-sentiment -n sentiment port-forward service/sentiment 18080:80
curl 'http://localhost:18080/api/sentiment?text=hello'
curl 'http://localhost:18080/api/sentiment?text=bad'
curl 'http://localhost:18080/api/sentiment?text=book'
```

Для проверки Ingress пробросьте порт сервиса ingress-nginx-controller и передайте заголовок Host.

```bash
kubectl --context sf-sentiment -n ingress-nginx port-forward svc/ingress-nginx-controller 18081:80
curl -H 'Host: sentiment.test' 'http://localhost:18081/api/sentiment?text=good'
```

Сервис публикует только маршрут /api через Ingress. Внутри кластера пробы проверяют готовность JVM, а Prometheus обращается к /actuator/prometheus. Пустой текст и строки длиннее 4096 символов возвращают HTTP 400.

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

Дашборд **Sentiment API** показывает частоту ответов каждого класса, число готовых реплик, p95 длительности HTTP-запросов и расход CPU по подам. Для появления временных рядов отправьте несколько запросов. Частоты рассчитываются на окне в две минуты.

HPA поддерживает от трёх до шести реплик с целевой загрузкой 65% от CPU request в 100m. Проверка состояния:

```bash
kubectl --context sf-sentiment -n sentiment get deployment,pods,svc,ingress,hpa
kubectl --context sf-sentiment -n sentiment describe hpa sentiment
```

## Проверка стенда

На двух узлах Minikube v1.34.1 образ для linux/arm64 занял 90 820 224 байта. Запросы через Ingress с Host `sentiment.test` вернули HTTP 200 для `hello`, `bad` и `book`. Ответы — `positive`, `negative` и `neutral` соответственно.

В отдельном прогоне 20 параллельных клиентов обращались к ClusterIP в течение 150 секунд. Получено 975 353 ответа HTTP 200, ещё 5 813 попыток завершились ошибкой клиента или HTTP-ответом другого класса. Генератор учитывал ошибки общим счётчиком. HPA зарегистрировал загрузку CPU в 320% от запрошенного ресурса и увеличил Deployment с трёх до шести готовых подов. Результат относится к локальному стенду и этому набору коротких запросов.
