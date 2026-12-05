# REST API Performance Report

## 1. Objective and hypothesis
El objetivo de este estudio es caracterizar el rendimiento base (Baseline) de la API REST de Project Library en el puerto 7070 bajo distintos niveles de concurrencia (1, 10, 50, 100) y aplicar una técnica de optimización que mejore la métrica principal en al menos un 20% a concurrencia 50.

**Hipótesis:** Dado que GET /books retorna los 10,000 registros completos de la base de datos en cada solicitud sin paginar (Error #20), el tamaño del payload y el costo de serialización degradan drásticamente la latencia p95 a medida que sube la concurrencia. Al implementar **Paginación** (GET /books?page=1&size=20), se espera reducir el tamaño de transferencia en ~99% y disminuir la latencia p95 en concurrencia 50 en más de un 20%.

## 2. Environment

| Item | Value |
| :--- | :--- |
| OS | Microsoft Windows 11 Home Single Language 10.0.26300 |
| CPU | 13th Gen Intel(R) Core(TM) i5-13420H |
| RAM | 15,7 GB |
| Java | openjdk version 26.0.2.1 2026-08-18 |
| Gradle | 9.7.1 |
| JVM flags | `-Xms512m -Xmx512m` |
| Javalin | 7.2.3 |
| JMeter | 5.6.3 |
| ab | 2.3 (Apache Lounge) |
| Dataset | 10,000 books, 1,000 members, 5,000 loans, 1,000 reservations |
| Port | 7070 |

*(Nota: El generador de carga y el servidor se ejecutaron en la misma máquina, compartiendo CPU y memoria; los resultados se analizan de forma relativa).*

## 3. Dataset
El dataset de pruebas (`database-bench.db`) y el archivo de identificadores (`docs/bench/book-ids.csv`) fueron generados mediante `BenchmarkSeed` (`./gradlew seedBench`) dentro de una única transacción SQLite, conteniendo exactamente 10,000 libros, 1,000 miembros, 5,000 préstamos (1,000 vencidos) y 1,000 reservas.

## 4. Method
1. El servidor se empaquetó mediante `./gradlew installDist` y se detuvo el daemon de Gradle (`./gradlew --stop`) antes de medir.
2. Para cada nivel de concurrencia (`1`, `10`, `50` y `100`), se inició un proceso limpio del servidor apuntando a `DB_URL=jdbc:sqlite:database-bench.db` con heap fijo (`-Xms512m -Xmx512m`).
3. En cada nivel se ejecutó 1 calentamiento (*warm-up*) descartado con `ab` y 1 con JMeter, seguidos de 3 corridas medidas con `ab -k -n 2000` y 3 corridas medidas de 60 segundos con JMeter CLI (`jmeter -n`).
4. Se reportan la mediana, mínimo y máximo de las 3 corridas válidas (0.00% de error) para la fila `GET /books`.

## 5. Baseline results

### JMeter (`GET /books`) — Mediana (Mín – Máx)

| Concurrency | RPS (mediana) | RPS (mín – máx) | p50 (ms) | p95 (ms) | p99 (ms) | Avg Bytes | Error % |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| 1 | 4.5 | 2.4 – 4.62 | 59 | 69 | 103.2 | 83057 | 0.00% |
| 10 | 2.77 | 2.7 – 2.81 | 902.2 | 955.65 | 1129.45 | 83057 | 0.00% |
| 50 | 2.48 | 1.63 – 2.63 | 4694.2 | 5190.55 | 6660.11 | 83057 | 0.00% |
| 100 | 3.25 | 1.58 – 4.61 | 6537.4 | 7200.6 | 7839.54 | 83057 | 0.00% |

### Apache Bench (`ab -k -n 2000 /books`) — Mediana

| Concurrency | RPS (mediana) | p50 (ms) | p95 (ms) | Document Length (bytes) | Failed requests |
| :--- | :--- | :--- | :--- | :--- | :--- |
| 1 | 31.53 | 29 | 46 | 82888 | 0 |
| 10 | 31.34 | 310 | 466 | 82888 | 0 |
| 50 | 24.64 | 1990 | 2763 | 82888 | 0 |
| 100 | 21.14 | 4629 | 6526 | 82888 | 0 |

### Selección de técnica
En el Baseline se verifica que Javalin 7.2.3 ya aplica compresión GZIP por defecto (entregando 82,888 bytes en lugar de ~1 MB sin comprimir), por lo que el Error #21 no aplica y se descarta la compresión. En cambio, devolver los 10,000 libros sin paginar (Error #20) eleva la latencia `p95` en JMeter a **5,190.55 ms** en concurrencia 50. Se elige **Paginación** (Sección 3.2) por ser la causa raíz del cuello de botella.

## 6. Technique and configuration
Se implementó **Paginación basada en offset/limit** sobre el endpoint `GET /books`:

- **Wrapper genérico (`Page<T>`):** Record inmutable que encapsula `items`, `page` (1-based), `size`, `total` y `totalPages`.
- **Acceso a datos (`BookDao`):** Se añadieron `listPage(int page, int size)` mediante `QueryBuilder` de ORMLite (`orderBy("id", true).offset((page - 1) * size).limit(size)`) y `count()` (`countOf()`), evitando cargar y serializar los 10,000 registros en memoria JVM por cada petición.
- **Lógica y validación (`BookService`):** Valores por defecto `page = 1` y `size = 20`, con límite máximo `MAX_SIZE = 100`. Parámetros fuera de rango (`page < 1`, `size < 1` o `size > 100`) lanzan `IllegalArgumentException`.
- **Controlador REST (`BookController`) y Frontend (`app.js`):** `GET /books` parsea `page` y `size` y responde HTTP `400 Bad Request` ante valores inválidos. El cliente web en `app.js` consume `res.items` y `res.total`.
- **Pruebas (`BookPaginationTest`):** Validan la paginación por defecto, última página parcial y rechazo con HTTP `400` ante entradas inválidas.

## 7. After results

### JMeter (`GET /books`, paginado por defecto `page=1&size=20`) — Mediana (Mín – Máx)

| Concurrency | RPS (mediana) | RPS (mín – máx) | p50 (ms) | p95 (ms) | p99 (ms) | Avg Bytes | Error % |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| 1 | 7.48 | 3.13 – 7.58 | 2 | 3 | 3 | 473 | 0.00% |
| 10 | 5.47 | 5.44 – 5.86 | 4.2 | 6 | 27 | 473 | 0.00% |
| 50 | 5.45 | 5.16 – 5.61 | 40 | 44.65 | 71.91 | 473 | 0.00% |
| 100 | 5.02 | 4.44 – 5.52 | 102.8 | 123.85 | 162.36 | 473 | 0.00% |

### Apache Bench (`ab -k -n 2000 /books`) — Mediana

| Concurrency | RPS (mediana) | p50 (ms) | p95 (ms) | Document Length (bytes) | Failed requests |
| :--- | :--- | :--- | :--- | :--- | :--- |
| 1 | 1503.53 | 1 | 1 | 340 | 0 |
| 10 | 3850.08 | 2 | 5 | 340 | 0 |
| 50 | 3667.32 | 12 | 26 | 340 | 0 |
| 100 | 2461.48 | 30 | 108 | 340 | 0 |

## 8. Comparison

### JMeter (`GET /books`) — Baseline vs After

| Concurrency | Baseline RPS | After RPS | Baseline p95 (ms) | After p95 (ms) | Reducción p95 | Baseline bytes | After bytes |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| 1 | 4.5 | 7.48 (+66.2%) | 69 | 3 | -95.7% | 83057 | 473 (-99.4%) |
| 10 | 2.77 | 5.47 (+97.5%) | 955.65 | 6 | -99.4% | 83057 | 473 (-99.4%) |
| **50** | **2.48** | **5.45 (+119.8%)** | **5190.55** | **44.65** | **-99.1%** | **83057** | **473 (-99.4%)** |
| 100 | 3.25 | 5.02 (+54.5%) | 7200.6 | 123.85 | -98.3% | 83057 | 473 (-99.4%) |

### Apache Bench (`GET /books`) — Baseline vs After

| Concurrency | Baseline RPS | After RPS | Mejora RPS | Baseline p95 (ms) | After p95 (ms) | Reducción p95 |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| 1 | 31.53 | 1503.53 | +4,668% (47.7x) | 46 | 1 | -97.8% |
| 10 | 31.34 | 3850.08 | +12,185% (122.8x) | 466 | 5 | -98.9% |
| **50** | **24.64** | **3667.32** | **+14,784% (148.8x)** | **2763** | **26** | **-99.1%** |
| 100 | 21.14 | 2461.48 | +11,544% (116.4x) | 6526 | 108 | -98.3% |

### Visualización de Latencia `p95` (JMeter `GET /books`, ms — menor es mejor)

```text
Concurrencia 1
  Baseline [69.00 ms]   |#
  After    [3.00 ms]    |

Concurrencia 10
  Baseline [955.65 ms]  |#######
  After    [6.00 ms]    |

Concurrencia 50 (Objetivo)
  Baseline [5190.55 ms] |####################################
  After    [44.65 ms]   |

Concurrencia 100
  Baseline [7200.60 ms] |##################################################
  After    [123.85 ms]  |#
## Appendix B: Declaración de Uso de IA (Código y Pruebas)

Se empleó asistencia de inteligencia artificial exclusivamente para acelerar la escritura, refactorización y verificación de los siguientes artefactos de código en el repositorio:

| Archivo / Componente | Acción | Descripción de la modificación |
| :--- | :--- | :--- |
| `src/main/java/.../bench/BenchmarkSeed.java` | Creación | Generación del script transaccional SQLite (`./gradlew seedBench`) para poblar 10,000 libros, 1,000 miembros, 5,000 préstamos y 1,000 reservas, además de exportar `docs/bench/book-ids.csv`. |
| `src/main/java/.../model/Page.java` | Creación | Implementación del `record` genérico inmutable `Page<T>` con metadatos de paginación (`items`, `page`, `size`, `total`, `totalPages`). |
| `src/main/java/.../dao/BookDao.java` | Modificación | Incorporación de consultas paginadas mediante `QueryBuilder` de ORMLite (`listPage` con `offset`/`limit` y `count` con `countOf()`). |
| `src/main/java/.../service/BookService.java` | Modificación | Implementación de la lógica de paginación por defecto (`page=1`, `size=20`), límite máximo (`MAX_SIZE=100`) y validación de rangos (`IllegalArgumentException`). |
| `src/main/java/.../controller/BookController.java` | Modificación | Parseo seguro de parámetros query (`page`, `size`) en `GET /books` y retorno de HTTP `400 Bad Request` ante entradas inválidas. |
| `src/main/resources/public/app.js` | Modificación | Adaptación del cliente web (`loadBooks` y `updateStats`) para consumir la estructura paginada (`res.items` y `res.total`). |
| `src/test/java/.../BookPaginationTest.java` | Creación | Suite de pruebas unitarias y de integración HTTP (`java.net.http.HttpClient`) verificando paginación por defecto, páginas parciales y manejo de errores HTTP `400`. |

### Proceso de validación
Todo el código generado o modificado fue revisado manualmente, compilado con Gradle 9.7.1 (`./gradlew installDist`) y validado mediante ejecución automatizada de pruebas (`./gradlew test`), garantizando cero regresiones funcionales antes de ejecutar los benchmarks comparativos.
