import os

files = {}

files["k8s/namespaces/namespace.yaml"] = """apiVersion: v1
kind: Namespace
metadata:
  name: eventticketing
"""

files["k8s/namespaces/monitoring-namespace.yaml"] = """apiVersion: v1
kind: Namespace
metadata:
  name: monitoring
"""

files["k8s/secrets/jwt-secret.yaml"] = """apiVersion: v1
kind: Secret
metadata:
  name: jwt-secret
  namespace: eventticketing
type: Opaque
data:
  jwt-secret: bXlTdXBlclNlY3JldEtleUZvckpXVEF1dGgxMjM0NTY=
"""

files["k8s/secrets/booking-postgres-secret.yaml"] = """apiVersion: v1
kind: Secret
metadata:
  name: booking-postgres-secret
  namespace: eventticketing
type: Opaque
data:
  POSTGRES_USER: cG9zdGdyZXM=
  POSTGRES_PASSWORD: cG9zdGdyZXM=
  POSTGRES_DB: ZXRkYi1ib29raW5ncw==
"""

files["k8s/pvcs/booking-postgres-pvc.yaml"] = """apiVersion: v1
kind: PersistentVolumeClaim
metadata:
  name: booking-postgres-pvc
  namespace: eventticketing
spec:
  accessModes:
    - ReadWriteOnce
  resources:
    requests:
      storage: 1Gi
"""

files["k8s/pvcs/neo4j-pvc.yaml"] = """apiVersion: v1
kind: PersistentVolumeClaim
metadata:
  name: neo4j-pvc
  namespace: eventticketing
spec:
  accessModes:
    - ReadWriteOnce
  resources:
    requests:
      storage: 2Gi
"""

files["k8s/pvcs/rabbitmq-pvc.yaml"] = """apiVersion: v1
kind: PersistentVolumeClaim
metadata:
  name: rabbitmq-pvc
  namespace: eventticketing
spec:
  accessModes:
    - ReadWriteOnce
  resources:
    requests:
      storage: 1Gi
"""

files["k8s/statefulsets/booking-postgres-statefulset.yaml"] = """apiVersion: apps/v1
kind: StatefulSet
metadata:
  name: booking-postgres
  namespace: eventticketing
spec:
  serviceName: booking-postgres
  replicas: 1
  selector:
    matchLabels:
      app: booking-postgres
  template:
    metadata:
      labels:
        app: booking-postgres
    spec:
      containers:
        - name: postgres
          image: postgres:17
          ports:
            - containerPort: 5432
          env:
            - name: POSTGRES_USER
              valueFrom:
                secretKeyRef:
                  name: booking-postgres-secret
                  key: POSTGRES_USER
            - name: POSTGRES_PASSWORD
              valueFrom:
                secretKeyRef:
                  name: booking-postgres-secret
                  key: POSTGRES_PASSWORD
            - name: POSTGRES_DB
              valueFrom:
                secretKeyRef:
                  name: booking-postgres-secret
                  key: POSTGRES_DB
          volumeMounts:
            - name: data
              mountPath: /var/lib/postgresql/data
          readinessProbe:
            exec:
              command: ["pg_isready", "-U", "postgres"]
            initialDelaySeconds: 10
            periodSeconds: 5
  volumeClaimTemplates:
    - metadata:
        name: data
      spec:
        accessModes: ["ReadWriteOnce"]
        resources:
          requests:
            storage: 1Gi
"""

files["k8s/statefulsets/neo4j-statefulset.yaml"] = """apiVersion: apps/v1
kind: StatefulSet
metadata:
  name: neo4j
  namespace: eventticketing
spec:
  serviceName: neo4j
  replicas: 1
  selector:
    matchLabels:
      app: neo4j
  template:
    metadata:
      labels:
        app: neo4j
    spec:
      containers:
        - name: neo4j
          image: neo4j:latest
          ports:
            - containerPort: 7474
            - containerPort: 7687
          env:
            - name: NEO4J_AUTH
              value: neo4j/neo4jpass
            - name: NEO4J_server_memory_heap_max__size
              value: 512m
          volumeMounts:
            - name: data
              mountPath: /data
          readinessProbe:
            httpGet:
              path: /
              port: 7474
            initialDelaySeconds: 30
            periodSeconds: 10
  volumeClaimTemplates:
    - metadata:
        name: data
      spec:
        accessModes: ["ReadWriteOnce"]
        resources:
          requests:
            storage: 2Gi
"""

files["k8s/statefulsets/rabbitmq-statefulset.yaml"] = """apiVersion: apps/v1
kind: StatefulSet
metadata:
  name: rabbitmq
  namespace: eventticketing
spec:
  serviceName: rabbitmq
  replicas: 1
  selector:
    matchLabels:
      app: rabbitmq
  template:
    metadata:
      labels:
        app: rabbitmq
    spec:
      containers:
        - name: rabbitmq
          image: rabbitmq:3-management
          ports:
            - containerPort: 5672
            - containerPort: 15672
          env:
            - name: RABBITMQ_DEFAULT_USER
              value: guest
            - name: RABBITMQ_DEFAULT_PASS
              value: guest
          volumeMounts:
            - name: data
              mountPath: /var/lib/rabbitmq
          readinessProbe:
            exec:
              command: ["rabbitmq-diagnostics", "ping"]
            initialDelaySeconds: 30
            periodSeconds: 10
  volumeClaimTemplates:
    - metadata:
        name: data
      spec:
        accessModes: ["ReadWriteOnce"]
        resources:
          requests:
            storage: 1Gi
"""

files["k8s/services/booking-postgres-svc.yaml"] = """apiVersion: v1
kind: Service
metadata:
  name: booking-postgres
  namespace: eventticketing
spec:
  clusterIP: None
  selector:
    app: booking-postgres
  ports:
    - port: 5432
      targetPort: 5432
"""

files["k8s/services/booking-service-svc.yaml"] = """apiVersion: v1
kind: Service
metadata:
  name: booking-service
  namespace: eventticketing
spec:
  type: ClusterIP
  selector:
    app: booking-service
  ports:
    - port: 8080
      targetPort: 8080
"""

files["k8s/services/neo4j-svc.yaml"] = """apiVersion: v1
kind: Service
metadata:
  name: neo4j
  namespace: eventticketing
spec:
  clusterIP: None
  selector:
    app: neo4j
  ports:
    - name: http
      port: 7474
      targetPort: 7474
    - name: bolt
      port: 7687
      targetPort: 7687
"""

files["k8s/services/rabbitmq-svc.yaml"] = """apiVersion: v1
kind: Service
metadata:
  name: rabbitmq
  namespace: eventticketing
spec:
  clusterIP: None
  selector:
    app: rabbitmq
  ports:
    - name: amqp
      port: 5672
      targetPort: 5672
    - name: management
      port: 15672
      targetPort: 15672
"""

files["k8s/configmaps/booking-service-configmap.yaml"] = """apiVersion: v1
kind: ConfigMap
metadata:
  name: booking-service-configmap
  namespace: eventticketing
data:
  SPRING_DATASOURCE_URL: jdbc:postgresql://booking-postgres:5432/etdb-bookings
  SPRING_RABBITMQ_HOST: rabbitmq
  SPRING_DATA_REDIS_HOST: redis
  SPRING_DATA_REDIS_PORT: "6379"
  SPRING_DATA_MONGODB_URI: mongodb://root:rootpass@mongo:27017/eventticketingmongo?authSource=admin
  SPRING_NEO4J_URI: bolt://neo4j:7687
  FEIGN_USER_SERVICE_URL: http://user-service:8080
  FEIGN_EVENT_SERVICE_URL: http://event-service:8080
  FEIGN_TICKET_SERVICE_URL: http://ticket-service:8080
  FEIGN_SALES_SERVICE_URL: http://sales-service:8080
"""

files["k8s/deployments/booking-service-deployment.yaml"] = """apiVersion: apps/v1
kind: Deployment
metadata:
  name: booking-service
  namespace: eventticketing
spec:
  replicas: 1
  selector:
    matchLabels:
      app: booking-service
  template:
    metadata:
      labels:
        app: booking-service
    spec:
      containers:
        - name: booking-service
          image: booking-service:latest
          imagePullPolicy: Never
          ports:
            - containerPort: 8080
          envFrom:
            - configMapRef:
                name: booking-service-configmap
          env:
            - name: SPRING_DATASOURCE_USERNAME
              valueFrom:
                secretKeyRef:
                  name: booking-postgres-secret
                  key: POSTGRES_USER
            - name: SPRING_DATASOURCE_PASSWORD
              valueFrom:
                secretKeyRef:
                  name: booking-postgres-secret
                  key: POSTGRES_PASSWORD
            - name: JWT_SECRET
              valueFrom:
                secretKeyRef:
                  name: jwt-secret
                  key: jwt-secret
          readinessProbe:
            httpGet:
              path: /actuator/health
              port: 8080
            initialDelaySeconds: 30
            periodSeconds: 10
          livenessProbe:
            httpGet:
              path: /actuator/health
              port: 8080
            initialDelaySeconds: 60
            periodSeconds: 30
"""

files["k8s/api-gateway/gateway-deployment.yaml"] = """apiVersion: apps/v1
kind: Deployment
metadata:
  name: api-gateway
  namespace: eventticketing
spec:
  replicas: 1
  selector:
    matchLabels:
      app: api-gateway
  template:
    metadata:
      labels:
        app: api-gateway
    spec:
      containers:
        - name: api-gateway
          image: api-gateway:latest
          imagePullPolicy: Never
          ports:
            - containerPort: 8080
          env:
            - name: JWT_SECRET
              valueFrom:
                secretKeyRef:
                  name: jwt-secret
                  key: jwt-secret
          readinessProbe:
            httpGet:
              path: /actuator/health
              port: 8080
            initialDelaySeconds: 20
            periodSeconds: 10
"""

files["k8s/api-gateway/gateway-service.yaml"] = """apiVersion: v1
kind: Service
metadata:
  name: api-gateway
  namespace: eventticketing
spec:
  type: NodePort
  selector:
    app: api-gateway
  ports:
    - port: 8080
      targetPort: 8080
      nodePort: 30080
"""

files["k8s/monitoring/prometheus/prometheus-configmap.yaml"] = """apiVersion: v1
kind: ConfigMap
metadata:
  name: prometheus-config
  namespace: monitoring
data:
  prometheus.yml: |
    global:
      scrape_interval: 15s
    scrape_configs:
      - job_name: user-service
        static_configs:
          - targets: ['user-service.eventticketing.svc.cluster.local:8080']
        metrics_path: /actuator/prometheus
      - job_name: event-service
        static_configs:
          - targets: ['event-service.eventticketing.svc.cluster.local:8080']
        metrics_path: /actuator/prometheus
      - job_name: booking-service
        static_configs:
          - targets: ['booking-service.eventticketing.svc.cluster.local:8080']
        metrics_path: /actuator/prometheus
      - job_name: ticket-service
        static_configs:
          - targets: ['ticket-service.eventticketing.svc.cluster.local:8080']
        metrics_path: /actuator/prometheus
      - job_name: sales-service
        static_configs:
          - targets: ['sales-service.eventticketing.svc.cluster.local:8080']
        metrics_path: /actuator/prometheus
"""

files["k8s/monitoring/prometheus/prometheus-pvc.yaml"] = """apiVersion: v1
kind: PersistentVolumeClaim
metadata:
  name: prometheus-pvc
  namespace: monitoring
spec:
  accessModes:
    - ReadWriteOnce
  resources:
    requests:
      storage: 5Gi
"""

files["k8s/monitoring/prometheus/prometheus-deployment.yaml"] = """apiVersion: apps/v1
kind: Deployment
metadata:
  name: prometheus
  namespace: monitoring
spec:
  replicas: 1
  selector:
    matchLabels:
      app: prometheus
  template:
    metadata:
      labels:
        app: prometheus
    spec:
      containers:
        - name: prometheus
          image: prom/prometheus:v2.51.2
          args:
            - --config.file=/etc/prometheus/prometheus.yml
            - --storage.tsdb.path=/prometheus
          ports:
            - containerPort: 9090
          volumeMounts:
            - name: config
              mountPath: /etc/prometheus
            - name: storage
              mountPath: /prometheus
          readinessProbe:
            httpGet:
              path: /-/ready
              port: 9090
            initialDelaySeconds: 30
            periodSeconds: 10
      volumes:
        - name: config
          configMap:
            name: prometheus-config
        - name: storage
          persistentVolumeClaim:
            claimName: prometheus-pvc
"""

files["k8s/monitoring/prometheus/prometheus-service.yaml"] = """apiVersion: v1
kind: Service
metadata:
  name: prometheus
  namespace: monitoring
spec:
  type: ClusterIP
  selector:
    app: prometheus
  ports:
    - port: 9090
      targetPort: 9090
"""

files["k8s/monitoring/grafana/dashboards/booking-dashboard.json"] = """{
  "title": "Booking Service Dashboard",
  "uid": "booking-service-dashboard",
  "tags": ["eventticketing", "booking"],
  "timezone": "browser",
  "schemaVersion": 36,
  "panels": [
    {
      "id": 1,
      "title": "Error Rate",
      "type": "timeseries",
      "datasource": "Loki",
      "targets": [
        {
          "expr": "sum(count_over_time({app=\\"eventticketing\\", service=\\"booking-service\\", level=\\"ERROR\\"} [1m])) by (service)",
          "legendFormat": "errors/min"
        }
      ]
    },
    {
      "id": 2,
      "title": "Saga State Transitions",
      "type": "logs",
      "datasource": "Loki",
      "targets": [
        {
          "expr": "{app=\\"eventticketing\\", service=\\"booking-service\\"} | json | message =~ \\"transitioning\\"",
          "legendFormat": "saga transitions"
        }
      ]
    },
    {
      "id": 3,
      "title": "RabbitMQ Event Audit",
      "type": "timeseries",
      "datasource": "Loki",
      "targets": [
        {
          "expr": "sum(count_over_time({app=\\"eventticketing\\", service=\\"booking-service\\"} | json | message =~ \\"Published|Consumed\\" [5m])) by (routingKey)",
          "legendFormat": "{{routingKey}}"
        }
      ]
    },
    {
      "id": 4,
      "title": "HTTP Request Rate",
      "type": "timeseries",
      "datasource": "Prometheus",
      "targets": [
        {
          "expr": "sum(rate(http_server_requests_seconds_count{job=\\"booking-service\\"}[5m])) by (uri, method)",
          "legendFormat": "{{method}} {{uri}}"
        }
      ]
    },
    {
      "id": 5,
      "title": "HTTP Latency P99",
      "type": "timeseries",
      "datasource": "Prometheus",
      "targets": [
        {
          "expr": "histogram_quantile(0.99, sum(rate(http_server_requests_seconds_bucket{job=\\"booking-service\\"}[5m])) by (le, uri))",
          "legendFormat": "p99 {{uri}}"
        }
      ]
    },
    {
      "id": 6,
      "title": "JVM Heap Usage",
      "type": "timeseries",
      "datasource": "Prometheus",
      "targets": [
        {
          "expr": "jvm_memory_used_bytes{job=\\"booking-service\\", area=\\"heap\\"}",
          "legendFormat": "heap used"
        }
      ]
    }
  ],
  "time": { "from": "now-1h", "to": "now" },
  "refresh": "30s"
}
"""

files["api-gateway/src/main/resources/application.yml"] = """spring:
  application:
    name: api-gateway
  cloud:
    gateway:
      server:
        webflux:
          routes:
            - id: user-service
              uri: http://user-service:8080
              predicates:
                - Path=/api/users/**, /api/auth/**
            - id: event-service
              uri: http://event-service:8080
              predicates:
                - Path=/api/events/**
            - id: booking-service
              uri: http://booking-service:8080
              predicates:
                - Path=/api/bookings/**
            - id: ticket-service
              uri: http://ticket-service:8080
              predicates:
                - Path=/api/tickets/**
            - id: sales-service
              uri: http://sales-service:8080
              predicates:
                - Path=/api/sales/**

server:
  port: 8080

jwt:
  secret: ${JWT_SECRET:bXlTdXBlclNlY3JldEtleUZvckpXVEF1dGgxMjM0NTY=}
  expiration: ${JWT_EXPIRATION_MS:86400000}

management:
  endpoints:
    web:
      exposure:
        include: health,info
"""

for path, content in files.items():
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", encoding="utf-8") as f:
        f.write(content)
    print(f"  created: {path}")

print(f"\nDone! {len(files)} files created.")