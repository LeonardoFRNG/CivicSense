# BE-01 — Contratos REST

Desde `backend/`, con Java 21 disponible mediante `JAVA_HOME` o `PATH`:

```powershell
.\mvnw.cmd clean test
.\mvnw.cmd spring-boot:run
```

La API escucha en `http://localhost:8080` por defecto. El frontend de Angular puede consultar los recursos desde `http://localhost:4200`. Para cambiar los orígenes permitidos, configura `civicsense.api.cors.allowed-origins` con una lista separada por comas o usa `CIVICSENSE_API_CORS_ALLOWED_ORIGINS`.

| GET | Tipo de contenido | Ejemplo |
| --- | --- | --- |
| `/api/inmuebles.geojson` | `application/geo+json` | [Inmuebles](examples/inmuebles.geojson) |
| `/api/zonas.geojson` | `application/geo+json` | [Zonas](examples/zonas.geojson) |
| `/api/inmuebles/{id}/explicacion` | `application/json` | [Explicación de I-001](examples/explicacion.json) |
| `/api/plan` | `application/json` | [Plan](examples/plan.json) |
| `/api/indicadores` | `application/json` | [Indicadores](examples/indicadores.json) |

[OpenAPI](openapi.yaml) describe los campos, tipos y códigos de respuesta. Las respuestas del proveedor sintético incluyen `X-Data-Source: mock`. CORS expone esa cabecera a los orígenes permitidos. En los perfiles `prod` y `production`, la API devuelve 503 hasta instalar un proveedor de datos.

- Los mapas son colecciones GeoJSON con coordenadas WGS84 en orden `[longitud, latitud]`. Cada zona aparece como un polígono y un cauce `LineString` con el mismo `id_zona`.
- Los identificadores son cadenas. Los niveles son `critico`, `alto`, `medio` y `bajo`. `por_nivel` cuenta inmuebles y `poblacion_critica` agrega la población de los inmuebles críticos. Las categorías demográficas pueden solaparse.
- Una explicación de un inmueble inexistente devuelve 404 con `{"error":"inmueble_no_encontrado"}`. Los factores son sintéticos y el motor calcula los aportes, las puntuaciones y los niveles a partir de ellos.
- Cada fila del plan representa un escenario independiente. `personas` cuenta la población cubierta por la medida y `personas_antes` y `personas_despues` ilustran la población en riesgo crítico dentro del escenario. Varias filas pueden cubrir los mismos inmuebles.

## Motor de riesgo provisional (BE-02 / KAN-15)

El puntaje se calcula como `redondear(amenaza × 0.40 + vf × 0.30 + vs × 0.20 + exposicion × 0.10)`. `vf` es la vulnerabilidad física y `vs` la social. Cada factor debe ser finito y estar entre 0 y 100, inclusive. Los pesos se configuran en `civicsense.risk.weights` con las claves `hazard`, `physical-vulnerability`, `social-vulnerability` y `exposure`. Cada peso debe estar entre 0 y 1 y la suma debe ser exactamente 1.

Cada aporte se expresa en puntos y equivale a factor por peso. Se redondea la suma al entero más cercano, con los valores terminados en .5 hacia arriba. La clasificación usa el entero resultante: 0–24 `bajo`, 25–49 `medio`, 50–74 `alto` y 75–100 `critico`. Las contribuciones se ordenan de mayor a menor aporte. La primera identifica el factor dominante y los empates se resuelven en el orden amenaza, vf, vs y exposición. El ranking asigna posiciones consecutivas por puntaje descendente y, en caso de empate, por `id_inmueble` ascendente.

Los indicadores y la línea base del plan usan las mismas evaluaciones que los inmuebles. En el plan sintético, la mitigación reevalúa I-001 con factores hipotéticos, la reubicación lo retira del conjunto expuesto de ese escenario y la vigilancia y la comunicación mantienen los factores iniciales.

## Pendiente de validación

La fórmula de riesgo, sus factores y umbrales, la unidad y ventana temporal de `umbral_lluvia`, el esquema definitivo de identificadores y la interpretación y orden de los escenarios de intervención requieren validación del equipo.
