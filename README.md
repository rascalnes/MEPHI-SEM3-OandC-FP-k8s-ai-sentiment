# MEPHI_SEM3_OrcCont_FP-k8s-ai-sentiment

Итоговый проект по дисциплине **«Оркестрация контейнеров»** (МИФИ, 3 семестр).

**Тема:** разработка и локальное развёртывание ИИ-приложения (mock-анализ тональности текста) в Kubernetes (Minikube) с мониторингом Prometheus + Grafana, балансировкой нагрузки и автоматическим масштабированием (HPA).

---

## Содержание

- [Стек](#стек)
- [Структура репозитория](#структура-репозитория)
- [Быстрый старт](#быстрый-старт)
- [Этап 0. Подготовка инфраструктуры](#этап-0-подготовка-инфраструктуры)
- [Этап 1. Java-приложение](#этап-1-java-приложение)
- [Этап 2. Контейнеризация](#этап-2-контейнеризация)
- [Этап 3. Развёртывание в Kubernetes](#этап-3-развёртывание-в-kubernetes)
- [Этап 4. Мониторинг](#этап-4-мониторинг)
- [Этап 5. Уборка](#этап-5-уборка)
- [Возникшие проблемы и решения](#возникшие-проблемы-и-решения)
- [Совместимость Linux ↔ Windows](#совместимость-linux--windows)
- [Скриншоты](#скриншоты)

---

## Стек

| Компонент | Версия | Назначение |
|---|---|---|
| Java (JDK) | Oracle OpenJDK 21.0.12 | язык приложения |
| Spring Boot | 3.3.5 | REST API + Actuator |
| Micrometer | (в составе Boot 3.3.5) | метрики → Prometheus |
| Maven | 3.9 (в Docker-образе) | сборка |
| Docker | 27.1.1 | контейнеризация |
| Minikube | v1.39.0 | локальный Kubernetes |
| Kubernetes | v1.37.0 | оркестрация |
| kubectl | v1.38.0 (client) | управление кластером |
| Helm | v3.22.2 | установка kube-prometheus-stack |
| kube-prometheus-stack | 96.13.1 (app v0.96.0) | Prometheus + Grafana + Alertmanager |
| ОС | Simply Linux 10.4 (ALT Linux), ядро 6.6 | хост |

---

## Структура репозитория

```
.
├── Dockerfile                  # multi-stage: maven → jlink → alpine
├── .dockerignore
├── pom.xml                     # Spring Boot 3.3.5, web + actuator + micrometer-prometheus
├── src/
│   └── main/
│       ├── java/ru/nes/sentiment/
│       │   ├── SentimentApplication.java
│       │   └── SentimentController.java
│       └── resources/
│           └── application.properties
├── k8s/
│   ├── deployment.yaml         # 3 реплики, probes, prometheus.io/* аннотации
│   ├── service.yaml            # LoadBalancer, 80 → 8080
│   ├── ingress.yaml            # nginx, host sentiment.local, path /api
│   ├── hpa.yaml                # autoscaling/v2, min 3, max 10, CPU 50%
│   └── servicemonitor.yaml     # ServiceMonitor для Prometheus
├── docs/
│   └── images/                 # 001.png … 044.png (включая 030_1 … 030_4)
└── README.md
```

---

## Быстрый старт

```bash
# 1. Кластер
minikube start --driver=docker --cpus=4 --memory=8192mb --nodes=2
minikube addons enable ingress
minikube addons enable metrics-server

# 2. Сборка образа и загрузка в кластер
docker build -t sentiment-api:1.0 .
minikube image load sentiment-api:1.0

# 3. Развёртывание приложения
kubectl apply -f k8s/

# 4. Проверка
kubectl get pods -l app=sentiment-api
curl "$(minikube service sentiment-api --url)/api/sentiment?text=hello"
# → {"sentiment":"positive"}

# 5. Мониторинг
kubectl create namespace monitoring
helm install prometheus prometheus-community/kube-prometheus-stack \
  --namespace monitoring \
  --set grafana.adminPassword=admin \
  --set prometheus.prometheusSpec.serviceMonitorSelectorNilUsesHelmValues=false

# 6. Доступ к UI
kubectl port-forward -n monitoring svc/prometheus-kube-prometheus-prometheus 9090:9090
kubectl port-forward -n monitoring svc/prometheus-grafana 3000:80
```

---

## Этап 0. Подготовка инфраструктуры

### Версии инструментов

```text
docker --version          → Docker version 27.1.1, build 59a4d52
docker compose version    → Docker Compose version 2.29.7
kubectl version --client  → Client Version: v1.38.0, Kustomize v5.8.3
minikube version          → v1.39.0 (commit 7a9f6a84...)
helm version              → v3.22.2 (Go 1.26.11)
```

![Рис. 1 (001.png). Версии docker, compose, kubectl, minikube, helm.](docs/images/001.png)

### Очистка старого кластера

```bash
minikube delete --all --purge
```

![Рис. 2 (002.png). Удаление старого кластера Minikube.](docs/images/002.png)

### Запуск кластера

```bash
minikube start --driver=docker --cpus=4 --memory=8192mb --nodes=2
```

Созданы control-plane `minikube` и worker `minikube-m02`.

![Рис. 3 (003.png). Запуск кластера Minikube (2 ноды, 4 CPU, 8192 МБ).](docs/images/003.png)

### Проверка состояния

```bash
minikube status
kubectl get nodes
kubectl cluster-info
```

Обе ноды `Ready`, версия Kubernetes `v1.37.0`, control-plane доступен по `https://192.168.49.2:8443`.

![Рис. 4 (004.png). Состояние кластера: ноды Ready, control-plane и CoreDNS работают.](docs/images/004.png)

### Включение аддонов

```bash
minikube addons enable ingress
minikube addons enable metrics-server
```

Включены аддоны `ingress` (controller v1.15.1) и `metrics-server` (v0.9.0). Ingress нужен для маршрутизации `/api`, metrics-server — для работы HPA (метрики CPU).

![Рис. 5 (005.png). Включение аддонов ingress и metrics-server.](docs/images/005.png)

### Helm-репозиторий

```bash
helm repo add prometheus-community https://prometheus-community.github.io/helm-charts
helm repo update
helm search repo prometheus-community/kube-prometheus-stack
```

Доступен чарт `kube-prometheus-stack` версии `96.13.1` (app v0.96.0).

![Рис. 6 (006.png). Добавление и обновление Helm-репозитория prometheus-community.](docs/images/006.png)

---

## Этап 1. Java-приложение

### Структура

```
src/main/java/ru/nes/sentiment/
  ├── SentimentApplication.java   — точка входа Spring Boot
  └── SentimentController.java    — REST-контроллер /api/sentiment
src/main/resources/
  └── application.properties      — порт 8080, actuator endpoints
```

GroupId `ru.nes`, ArtifactId `MEPHI_SEM3_OrcCont_FP-k8s-ai-sentiment`, JDK 21.

### Зависимости (`pom.xml`)

- `spring-boot-starter-web` — REST API;
- `spring-boot-starter-actuator` — `/actuator/health`, метрики;
- `micrometer-registry-prometheus` — экспорт `/actuator/prometheus`.

В `<build>` задано `<finalName>sentiment-api</finalName>`, чтобы jar назывался `sentiment-api.jar` (упрощает Dockerfile).

### Код контроллера

```java
@RestController
@RequestMapping("/api")
public class SentimentController {
    @GetMapping("/sentiment")
    public Map<String, String> sentiment(@RequestParam(defaultValue = "") String text) {
        String lower = text.toLowerCase();
        String result;
        if (lower.contains("hello") || lower.contains("good") || lower.contains("love")
                || lower.contains("happy") || lower.contains("great") || lower.contains("excellent")) {
            result = "positive";
        } else if (lower.contains("bad") || lower.contains("hate") || lower.contains("sad")
                || lower.contains("terrible") || lower.contains("awful")) {
            result = "negative";
        } else {
            result = "neutral";
        }
        return Map.of("sentiment", result);
    }
}
```

### Сборка Maven

```bash
mvn clean package -DskipTests
```

Сборка успешна, получен `target/sentiment-api.jar`.

![Рис. 7 (007.png). Сборка Maven: BUILD SUCCESS, jar sentiment-api.jar.](docs/images/007.png)

### Локальный запуск

```bash
java -jar target/sentiment-api.jar
```

Spring Boot стартует за ~1.9 с, Tomcat слушает порт 8080, экспонировано 4 endpoint'а Actuator.

![Рис. 8 (008.png). Локальный запуск приложения: Started SentimentApplication.](docs/images/008.png)

### Проверка эндпоинтов

```bash
curl "http://localhost:8080/api/sentiment?text=I+love+this"  # → {"sentiment":"positive"}
curl "http://localhost:8080/api/sentiment?text=this+is+bad"  # → {"sentiment":"negative"}
curl "http://localhost:8080/actuator/health"                 # → {"status":"UP",...}
curl -s "http://localhost:8080/actuator/prometheus" | head   # → метрики JVM/HTTP
```

![Рис. 9 (009.png). Проверка /api/sentiment, /actuator/health и /actuator/prometheus.](docs/images/009.png)

### Остановка

Процесс остановлен `Ctrl+C`; в логе видно завершение `DispatcherServlet`.

![Рис. 10 (010.png). Остановка локального приложения.](docs/images/010.png)

---

## Этап 2. Контейнеризация

### Multi-stage Dockerfile с `jlink`

Первая сборка на `eclipse-temurin:21-jre-alpine` дала образ **239 МБ**, что превышает требование <150 МБ. Решение — три стадии:

1. **build**: `maven:3.9-eclipse-temurin-21` — сборка jar;
2. **jre-build**: `eclipse-temurin:21-jdk-alpine` — `jlink` собирает кастомный JRE только с нужными модулями (`java.base`, `java.logging`, `java.xml`, `java.naming`, `java.desktop`, `java.management`, `java.security.jgss`, `java.instrument`, `jdk.unsupported`, `jdk.management`);
3. **runtime**: `alpine:3.20` + кастомный JRE + jar, non-root пользователь `app`.

```dockerfile
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app
COPY pom.xml .
RUN mvn -q -B dependency:go-offline
COPY src ./src
RUN mvn -q -B clean package -DskipTests

FROM eclipse-temurin:21-jdk-alpine AS jre-build
RUN jlink \
    --add-modules java.base,java.logging,java.xml,java.naming,java.desktop,\
java.management,java.security.jgss,java.instrument,jdk.unsupported,jdk.management \
    --strip-debug --no-man-pages --no-header-files --compress=2 \
    --output /customjre

FROM alpine:3.20
RUN addgroup -S app && adduser -S app -G app
COPY --from=jre-build /customjre /opt/java
ENV JAVA_HOME=/opt/java
ENV PATH="${JAVA_HOME}/bin:${PATH}"
WORKDIR /app
COPY --from=build /app/target/sentiment-api.jar app.jar
USER app
EXPOSE 8080
ENTRYPOINT ["java","-XX:+UseContainerSupport","-XX:MaxRAMPercentage=75.0","-jar","app.jar"]
```

### Сборка образа

```bash
docker build -t sentiment-api:1.0 .
```

![Рис. 11 (011.png). Сборка Docker-образа: naming to docker.io/library/sentiment-api:1.0.](docs/images/011.png)

### Размер образа

```bash
docker images sentiment-api:1.0
```

**SIZE = 94.1 MB** — укладывается в требование <150 МБ.

![Рис. 12 (012.png). Размер образа sentiment-api:1.0 — 94.1 МБ.](docs/images/012.png)

### Запуск контейнера

```bash
docker run --rm -p 8181:8080 sentiment-api:1.0
```

Контейнер стартует, Spring Boot работает на Java 21.0.13.1, пользователь `app` (non-root).

![Рис. 13 (013.png). Запуск контейнера: Started SentimentApplication.](docs/images/013.png)

### Проверка контейнера

```bash
curl "http://localhost:8181/api/sentiment?text=hello"  # → {"sentiment":"positive"}
curl "http://localhost:8181/actuator/health"           # → {"status":"UP",...}
```

![Рис. 14 (014.png). Проверка контейнера: positive и health UP.](docs/images/014.png)

### Загрузка образа в Minikube

```bash
minikube image load sentiment-api:1.0
minikube image ls | grep sentiment-api
```

Образ загружен в кластер: `docker.io/library/sentiment-api:1.0`. Это критичный шаг при драйвере `docker` — без него поды получат `ImagePullBackOff`.

![Рис. 15 (015.png). Загрузка образа в Minikube и проверка image ls.](docs/images/015.png)

---

## Этап 3. Развёртывание в Kubernetes

### Манифесты (`k8s/`)

- `deployment.yaml` — 3 реплики, `imagePullPolicy: IfNotPresent`, `readinessProbe`/`livenessProbe` на `/actuator/health`, аннотации `prometheus.io/*`, requests/limits CPU/RAM;
- `service.yaml` — тип `LoadBalancer`, порт 80 → targetPort `http` (8080);
- `ingress.yaml` — `ingressClassName: nginx`, хост `sentiment.local`, путь `/api` (Prefix);
- `hpa.yaml` — `autoscaling/v2`, min 3, max 10, CPU utilization 50%.

### Применение

```bash
kubectl apply -f k8s/
```

![Рис. 16 (016.png). Применение манифестов: deployment, hpa, ingress, service created.](docs/images/016.png)

### Поды после развёртывания

```bash
kubectl get pods -l app=sentiment-api -w
```

Три пода перешли в `1/1 Running`.

![Рис. 17 (017.png). Три пода sentiment-api в статусе Running.](docs/images/017.png)

### Сводная проверка

```bash
kubectl get deployment,svc,ingress,hpa -l app=sentiment-api
```

Deployment 3/3, Service LoadBalancer (EXTERNAL-IP `<pending>` — норма для Minikube), Ingress и HPA созданы.

![Рис. 18 (018.png). Сводка: Deployment, Service, Ingress, HPA.](docs/images/018.png)

### Доступ через Service

```bash
minikube service sentiment-api --url
curl "$(minikube service sentiment-api --url)/api/sentiment?text=hello"
```

Получен URL `http://192.168.49.2:31005`, запрос вернул `{"sentiment":"positive"}`.

![Рис. 19 (019.png). Доступ через Service LoadBalancer: positive.](docs/images/019.png)

### Доступ через Ingress

```bash
curl -H "Host: sentiment.local" "http://$(minikube ip)/api/sentiment?text=hello"
```

Ответ: `{"sentiment":"positive"}` — Ingress маршрутизирует `/api` на сервис.

![Рис. 20 (020.png). Доступ через Ingress: positive.](docs/images/020.png)

### HPA до нагрузки

```bash
kubectl get hpa sentiment-api
```

`TARGETS cpu: ...%/50%`, `REPLICAS 3`.

![Рис. 21 (021.png). HPA до нагрузки: 3 реплики.](docs/images/021.png)

### Запуск нагрузки

```bash
kubectl run load --image=busybox --restart=Never -- sh -c \
  "while true; do wget -q -O- http://sentiment-api/api/sentiment?text=hello >/dev/null; done"
```

![Рис. 22 (022.png). Запуск pod'а нагрузки (busybox).](docs/images/022.png)

### HPA под нагрузкой

```bash
kubectl get hpa sentiment-api -w
```

CPU вырос до 100%+ от request, HPA увеличил число реплик до 7, затем до 10.

![Рис. 23 (023.png). HPA под нагрузкой: CPU 100%+, реплики 7–10.](docs/images/023.png)

### Поды после масштабирования

```bash
kubectl get pods -l app=sentiment-api
```

В списке 7–10 подов в статусе Running.

![Рис. 24 (024.png). Поды после масштабирования HPA.](docs/images/024.png)

### Снятие нагрузки

```bash
kubectl delete pod load
```

![Рис. 25 (025.png). Удаление pod'а нагрузки.](docs/images/025.png)

### HPA после снятия нагрузки (scale-down)

Через 5–10 минут (stabilization window) HPA вернулся к 3 репликам, `TARGETS ~1–5%/50%`, `ScalingActive True`.

![Рис. 26 (026.png). HPA после снятия нагрузки: 3 реплики, ScalingActive True.](docs/images/026.png)

---

## Этап 4. Мониторинг

### Установка `kube-prometheus-stack`

```bash
kubectl create namespace monitoring
helm install prometheus prometheus-community/kube-prometheus-stack \
  --namespace monitoring \
  --set grafana.adminPassword=admin \
  --set prometheus.prometheusSpec.serviceMonitorSelectorNilUsesHelmValues=false
```

Чарт установлен, `STATUS: deployed`. Флаг `serviceMonitorSelectorNilUsesHelmValues=false` снимает ограничение на выбор ServiceMonitor'ов — Prometheus подхватывает все, включая наш.

![Рис. 27 (027.png). Установка kube-prometheus-stack: STATUS deployed.](docs/images/027.png)

### Поды мониторинга

```bash
kubectl get pods -n monitoring -w
```

Все поды Running: Grafana 3/3, Prometheus 2/2, Alertmanager 2/2, operator, kube-state-metrics, node-exporter.

![Рис. 28 (028.png). Поды мониторинга в статусе Running.](docs/images/028.png)

### ServiceMonitor для приложения

```bash
kubectl apply -f k8s/servicemonitor.yaml
kubectl get servicemonitor -n monitoring
kubectl describe servicemonitor sentiment-api -n monitoring
```

ServiceMonitor создан в namespace `monitoring`, селектит Service `sentiment-api` в namespace `default` по метке `app=sentiment-api`, скрейпит `/actuator/prometheus` на порту `http` каждые 15 с. `Status: Accepted=True`, привязан к `prometheus-kube-prometheus-prometheus`.

![Рис. 29 (029.png). ServiceMonitor sentiment-api: created, Accepted=True.](docs/images/029.png)

### Проброс портов Prometheus и Grafana

```bash
kubectl port-forward -n monitoring svc/prometheus-kube-prometheus-prometheus 9090:9090
kubectl port-forward -n monitoring svc/prometheus-grafana 3000:80
```

![Рис. 30.1 (030_1.png). Проброс порта Prometheus (9090).](docs/images/030_1.png)
![Рис. 30.2 (030_2.png). Проброс порта Grafana (3000).](docs/images/030_2.png)
![Рис. 30.3 (030_3.png). Проверка доступности Prometheus в браузере.](docs/images/030_3.png)
![Рис. 30.4 (030_4.png). Проверка доступности Grafana в браузере.](docs/images/030_4.png)

### Prometheus targets

На странице `/targets` виден таргет `serviceMonitor/monitoring/sentiment-api/0` в статусе **UP**. Остальные таргеты (etcd, controller-manager, scheduler) в Minikube могут быть DOWN из-за привязки к loopback — это особенность локального кластера, не влияет на мониторинг приложения.

![Рис. 31 (031.png). Prometheus /targets: sentiment-api UP.](docs/images/031.png)

### Метрики приложения в Prometheus

Запрос `jvm_memory_used_bytes{application="sentiment-api"}` возвращает 24 серии (heap/nonheap, Eden/Survivor/Tenured/Metaspace).

![Рис. 32 (032.png). Метрики JVM в Prometheus: 24 серии.](docs/images/032.png)

Запрос `http_server_requests_seconds_count{application="sentiment-api"}` возвращает 7 серий (URI `/api/sentiment`, `/actuator/health`, `/actuator/prometheus`).

![Рис. 33 (033.png). Метрики HTTP в Prometheus: 7 серий.](docs/images/033.png)

### Вход в Grafana

Grafana доступна по `http://localhost:3000`, логин `admin`, пароль `admin`. На главной — обзор стека: Kubernetes Monitoring (1 cluster, 21 pods), Metrics & infrastructure (2.21 K metrics).

![Рис. 34 (034.png). Главная страница Grafana после входа.](docs/images/034.png)

### Проверка Data Source

Connections → Data sources → Prometheus → Save & Test: `Successfully queried the Prometheus API`.

![Рис. 35 (035.png). Проверка подключения Grafana к Prometheus.](docs/images/035.png)

### Дашборд 12900 (SpringBoot APM Dashboard)

Импортирован дашборд ID 12900. Выбраны `Application: sentiment-api`, `Instance: All`. Видны: Uptime 1.8 hours, Heap Used 5.6%, Non-Heap 5.3%, CPU Usage, Load Average, Eden Space, Survivor Space, Tenured Gen — все панели с данными.

![Рис. 36 (036.png). Дашборд 12900 (SpringBoot APM) с данными.](docs/images/036.png)

### Собственный дашборд «Sentiment API — JVM & HTTP»

Создан дашборд с шестью панелями:

- Heap Memory — `sum by (area) (jvm_memory_used_bytes{application="sentiment-api"})`;
- HTTP Requests Rate — `sum(rate(http_server_requests_seconds_count{application="sentiment-api"}[1m]))`;
- HTTP Request Duration (p95) — `histogram_quantile(0.95, sum by (le) (rate(http_server_requests_seconds_bucket{application="sentiment-api"}[1m])))`;
- CPU Usage — `process_cpu_usage{application="sentiment-api"}`;
- Threads — `jvm_threads_live_threads{application="sentiment-api"}`;
- GC Pause — `rate(jvm_gc_pause_seconds_sum{application="sentiment-api"}[1m])`.

![Рис. 37 (037.png). Собственный дашборд «My»: 6 панелей с данными (включая p95).](docs/images/037.png)

### Дашборд 4701 (JVM Micrometer) — попытка

Дашборд 4701 импортирован, переменные `$application` и `$instance` выбраны корректно (`sentiment-api`, `10.244.0.18:8080`), но панели показывают `N/A` / `No data`. Причина: дашборд 4701 рассчитан на старые имена метрик Micrometer 1.5–1.8; Spring Boot 3.3.5 использует Micrometer 1.13, где часть метрик переименована (`jvm_gc_memory_allocated_bytes_total` → `jvm_gc_memory_allocated_bytes` и т.д.). Дашборд 12900 и собственный дашборд работают корректно.

![Рис. 38 (038.png). Дашборд 4701: переменные выбраны, но панели N/A (несовместимость имён метрик).](docs/images/038.png)

### Поды мониторинга (повторная проверка)

```bash
kubectl get pods -n monitoring
```

![Рис. 39 (039.png). Все поды мониторинга Running.](docs/images/039.png)

### HPA вернулся к 3 репликам

```bash
kubectl get hpa sentiment-api
```

`REPLICAS 3`, `TARGETS ~1–5%/50%`.

![Рис. 40 (040.png). HPA после ожидания: 3 реплики.](docs/images/040.png)

---

## Этап 5. Уборка

### Удаление приложения

```bash
kubectl delete -f k8s/
```

![Рис. 41 (041.png). Удаление манифестов приложения.](docs/images/041.png)

### Удаление мониторинга

```bash
helm uninstall prometheus -n monitoring
kubectl delete namespace monitoring
```

![Рис. 42 (042.png). Удаление Helm-релиза и namespace monitoring.](docs/images/042.png)

### Проверка чистоты кластера

```bash
kubectl get pods,svc,ingress,hpa -A
```

В кластере остались только системные поды `kube-system`; ресурсов `sentiment-api` и `monitoring` нет.

![Рис. 43 (043.png). Проверка: ресурсы приложения и мониторинга удалены.](docs/images/043.png)

### Удаление кластера Minikube (опционально)

```bash
minikube delete
```

![Рис. 44 (044.png). Удаление кластера Minikube.](docs/images/044.png)

---

## Возникшие проблемы и решения

| № | Проблема                                                                           | Причина                                                                                                                          | Решение                                                                                                          |
|---|------------------------------------------------------------------------------------|----------------------------------------------------------------------------------------------------------------------------------|------------------------------------------------------------------------------------------------------------------|
| 1 | Docker-образ 239 МБ (требование <150 МБ)                                           | `eclipse-temurin:21-jre-alpine` содержит полный JRE (~180 МБ) + jar                                                              | Multi-stage с `jlink`: кастомный JRE только с нужными модулями → образ **94 МБ** (рис. 12)                       |
| 2 | WARN `JvmGcMetrics: GarbageCollectionNotificationInfo is not present`              | В `jlink --add-modules` не был включён `jdk.management`                                                                          | Добавлен модуль `jdk.management` → WARN исчез, размер 94.1 МБ                                                    |
| 3 | Ingress отдавал 404 на `/api/sentiment`                                            | Аннотация `nginx.ingress.kubernetes.io/rewrite-target: /` переписывала путь в `/`                                                | Аннотация удалена — приложение само обрабатывает `/api/...` (рис. 20)                                            |
| 4 | HPA: `FailedGetResourceMetric` сразу после старта                                  | metrics-server ещё не собрал метрики (нужно ~30–60 с)                                                                            | Временное явление; после первого цикла нагрузки HPA показывает `ScalingActive True` (рис. 23, 26)                |
| 5 | HPA не снижал реплики после снятия нагрузки                                        | Stabilization window по умолчанию — 5 минут                                                                                      | Ожидание 5–10 минут → `REPLICAS 3` (рис. 26, 40)                                                                 |
| 6 | Дашборд 4701 (JVM Micrometer) — `N/A` на панелях                                   | Дашборд ожидает старые имена метрик Micrometer 1.5–1.8; Spring Boot 3.3.5 использует Micrometer 1.13                             | Использованы дашборд 12900 (рис. 36) и собственный дашборд (рис. 37); 4701 оставлен как попытка (рис. 38)        |
| 7 | Prometheus targets `kube-etcd`, `kube-controller-manager`, `kube-scheduler` — DOWN | В Minikube control-plane компоненты слушают на loopback (`127.0.0.1`), Prometheus из пода не может достучаться по `192.168.49.2` | Особенность Minikube; не влияет на мониторинг приложения (`sentiment-api` UP, рис. 31)                           |
| 8 | Порт 9090 занят при `port-forward`                                                 | На хосте уже слушал другой процесс                                                                                               | Использован альтернативный локальный порт (или освобождён 9090); Grafana — 3000 (рис. 30.1–30.4)                 |
| 9 | Совместимость Linux ↔ Windows                                                      | На Windows kubectl v1.32.2 (старее сервера v1.37.0 на 5 minor), Helm v3.22.2; на Linux kubectl v1.38.0, Helm v3.22.2             | Helm зафиксирован на 3.22.2 на обеих машинах; kubectl на Linux в пределах ±1 minor; манифесты в git — переносимы |

---

## Совместимость Linux ↔ Windows

Проект переносим между Simply Linux 10.4 и Windows 11 (ДЗ №1–2) при условиях:

1. **Helm зафиксирован на v3.22.2** на обеих машинах (Linux: `~/.local/bin/helm`, Windows: `choco`/бинарь).
2. **kubectl**: на Linux v1.38.0 (в пределах ±1 minor к серверу v1.37.0); на Windows v1.32.2 — работает для базовых операций (`get`, `apply`, `delete`), но при возврате на Windows желательно обновить до 1.37.x.
3. **minikube v1.39.0** — одинаковая на обеих ОС.
4. **Docker-образы** переносимы (Linux 27.1.1 ↔ Windows 28.0.4).
5. **Манифесты, Dockerfile, код** — в git; различия только в драйвере minikube (`--driver=docker` на обеих).

---

## Скриншоты

Все скриншоты лежат в `docs/images/`:

- `001.png` … `029.png` — этапы 0–3 и начало этапа 4;
- `030_1.png` … `030_4.png` — проброс портов Prometheus/Grafana (4 терминала);
- `031.png` … `044.png` — этап 4 (продолжение) и этап 5.

Полный отчёт с описанием — в `Report.html` (или `Report.pdf`).

---

## Лицензия

Учебный проект (МИФИ, 3 семестр, дисциплина «Оркестрация контейнеров»).