# CivicSense Backend

API REST en Java 21 y Spring Boot 4.2.0 para el cálculo determinista y explicable del riesgo territorial por inmueble en Barranquilla.

## Requisitos

- **Java 21** (JDK 21+)
- No requiere instalación global de Maven; se incluye Maven Wrapper (`./mvnw` / `.\mvnw.cmd`).
- El perfil normal lee el sample limpio en `data-pipeline/data/processed/csv`. Configura `CIVICSENSE_RISK_CSV_DIR` si ejecutas el backend fuera del monorepo. El perfil `risk-fixtures` usa diez inmuebles de prueba en memoria.

## Ejecutar pruebas

Desde la carpeta `backend/`:

```bash
# Linux / macOS / Git Bash
./mvnw test

# Windows PowerShell / CMD
.\mvnw.cmd test
```

## Ejecutar la aplicación

Desde la carpeta `backend/`:

```bash
# Linux / macOS / Git Bash
./mvnw spring-boot:run

# Windows PowerShell / CMD
.\mvnw.cmd spring-boot:run
```

La API quedará disponible en `http://localhost:8080/api/v1/inmuebles` y el estado de salud en `http://localhost:8080/actuator/health`.

## Endpoints principales

- `GET /api/v1/inmuebles/{id}/riesgo`: calcula el puntaje (0-100), nivel y contribución por factor de un inmueble (ej. `INM-0123`).
- `GET /api/v1/inmuebles/riesgo?zona=&barrio=&nivel=&amenaza=&page=0&size=20`: lista priorizada por puntaje descendente con `posicion` (1 = mayor riesgo), filtros y paginación.
- `GET /api/v1/inmuebles/{id}/riesgo/explicacion`: incluye una explicación ciudadana en lenguaje sencillo mediante QVAC (con respaldo automático de plantilla fija).
- `GET /api/v1/plan?zona=ZI-01` devuelve la recomendación, la cobertura y el impacto simulado por zona. Omite `zona` para consultar el plan completo.
- `GET /api/v1/plan/resumen` devuelve la línea base y la meta de reducción agregadas.

Consulta el [contrato de riesgo y plan por zona](../docs/api/riesgo-por-inmueble.md) y los [contratos de mapas e indicadores](docs/api/README.md).

## Configuración (`src/main/resources/application.yml`)

- `civicsense.risk.version`: versión del modelo de pesos devuelta en cada respuesta (por defecto `v1.0`).
- `civicsense.risk.weights.*`: pesos del modelo aditivo. Deben sumar `1.0` para que la aplicación arranque.
- `civicsense.risk.thresholds.*`: cortes de clasificación (`critico`, `alto`, `medio`).
- `civicsense.qvac.*`: configuración opcional de conexión con el servidor local QVAC (`enabled`, `base-url`, `chat-completions-path`, `model`, `timeout-ms`).

Configura los orígenes de Angular con `civicsense.api.cors.allowed-origins` en `application.properties`. El valor por defecto es `http://localhost:4200`.
