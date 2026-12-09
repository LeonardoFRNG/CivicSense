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
- Una explicación de un inmueble inexistente devuelve 404 con `{"error":"inmueble_no_encontrado"}`. En el ejemplo, `vf` y `vs` representan vulnerabilidad física y social. Los valores de factores, aportes y puntuaciones son sintéticos.
- Cada fila del plan representa un escenario independiente. `personas` cuenta la población cubierta por la medida y `personas_antes` y `personas_despues` ilustran la población en riesgo crítico dentro del escenario. Varias filas pueden cubrir los mismos inmuebles.

## Pendiente de validación

La fórmula de riesgo, sus factores y umbrales, la unidad y ventana temporal de `umbral_lluvia`, el esquema definitivo de identificadores y la interpretación y orden de los escenarios de intervención requieren validación del equipo.
