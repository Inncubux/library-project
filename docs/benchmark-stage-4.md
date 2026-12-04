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
*(Pendiente de completar tras implementar Paginación).*

## 7. After results
*(Pendiente de completar tras medir el After).*

## 8. Comparison

| Concurrency | Baseline RPS | After RPS | Baseline p95 (ms) | After p95 (ms) | Baseline bytes | After bytes |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| 1 | | | | | | |
| 10 | | | | | | |
| 50 | | | | | | |
| 100 | | | | | | |

## 9. Threats to validity
- **Ejecución en una sola máquina:** El cliente (JMeter/`ab`) y el servidor Javalin compiten por los mismos núcleos de CPU y memoria RAM; por tanto, las comparaciones son válidas de forma relativa y no absoluta.
- **Caché de páginas del SO sobre SQLite:** Las lecturas repetidas sobre `database-bench.db` aprovechan la caché del sistema operativo, reduciendo la latencia de disco frente a un escenario frío.
- **Gestión de conexiones Keep-Alive en `ab` bajo Windows:** A partir de concurrencia 50, `ab` registra `Keep-Alive requests: 0` por gestión de sockets locales en Windows, mientras que JMeter mantiene conexiones persistentes mediante HttpClient4.

## 10. Conclusion
*(Pendiente de completar tras medir el After).*

## Appendix: raw evidence
- Evidencia cruda Baseline: `docs/bench/baseline/`
- Plan de pruebas JMeter y CSV de IDs: `docs/bench/library.jmx`, `docs/bench/book-ids.csv`
- Evidencia cruda After: `docs/bench/after/`
