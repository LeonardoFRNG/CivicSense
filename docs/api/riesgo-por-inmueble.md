# API de Riesgo Explicable por Inmueble (KAN-15)

Contrato técnico y modelo determinista de cálculo de riesgo territorial para inmuebles de **CivicSense** (Barranquilla, Colombia).

---

## 1. Modelo matemático y fórmula

El cálculo es **100 % determinista y reproducible** (sin IA generativa ni aleatoriedad). Ante la misma entrada de inmueble y la misma versión de pesos, siempre produce el mismo resultado.

### Fórmula general

$$\text{puntaje} = \text{redondear}\left(\left(\sum_{i=1}^{n} \text{peso}_i \times \text{valor_normalizado}_i\right) \times 100,\ 2\right)$$

Para cada factor $i$:

- `valor_normalizado`: número en el rango $[0.00,\ 1.00]$ publicado con hasta cuatro decimales.
- Cada aporte se calcula con el valor normalizado completo. Para publicarlo, se trunca a dos decimales y se asignan los centésimos restantes en orden de mayor resto, con el código del factor como desempate.
- La suma de las contribuciones publicadas coincide con `puntaje` a dos decimales.
- Los factores se devuelven ordenados de **mayor a menor `contribucion`**.

---

## 2. Factores, pesos y normalización

| Grupo | Código | Nombre | Peso base (`v1.0`) | Regla de normalización $[0, 1]$ |
| :--- | :--- | :--- | :---: | :--- |
| `AMENAZA` | `NIVEL_AMENAZA` | Nivel de amenaza | `0.20` | `ALTA = 1.0`, `MEDIA = 0.6`, `BAJA = 0.3` |
| `AMENAZA` | `DIST_CAUCE` | Distancia al cauce | `0.10` | Solo `INUNDACION`: $1 - \min(\text{distanciaMetros} / 300,\ 1)$ |
| `AMENAZA` | `PENDIENTE` | Pendiente del terreno | `0.10` | Solo `DESLIZAMIENTO`: $\min(\text{pendienteGrados} / 45,\ 1)$ |
| `VULNERABILIDAD_FISICA` | `MATERIAL` | Material de construcción | `0.10` | `PRECARIO = 1.0`, `MIXTO = 0.6`, `SOLIDO = 0.2` |
| `VULNERABILIDAD_FISICA` | `ESTADO_ESTRUCTURAL` | Estado estructural | `0.10` | `MALO = 1.0`, `REGULAR = 0.5`, `BUENO = 0.0` |
| `VULNERABILIDAD_FISICA` | `OCUPACION_INFORMAL` | Ocupación informal | `0.05` | `true = 1.0`, `false = 0.0` |
| `VULNERABILIDAD_SOCIAL` | `POBLACION_VULNERABLE` | Población vulnerable | `0.15` | $\min((\text{menores5} + \text{adultosMayores} + \text{discapacidad}) / \text{totalPersonas},\ 1)$ |
| `VULNERABILIDAD_SOCIAL` | `GRUPO_SISBEN` | Grupo SISBÉN | `0.05` | `A = 1.0`, `B = 0.75`, `C = 0.5`, `D = 0.25` |
| `EXPOSICION` | `PERSONAS_EXPUESTAS` | Personas expuestas | `0.10` | $\min(\text{personas} / 8,\ 1)$ |
| `EXPOSICION` | `EVENTOS_PREVIOS` | Eventos previos registrados | `0.05` | $\min(\text{eventos} / 3,\ 1)$ |

**Suma total de pesos base:** `1.00`.

### Regla de factores de sitio según tipo de amenaza

El bloque `AMENAZA` conserva siempre un peso efectivo total de `0.40`:

- **`INUNDACION`**: aplica `DIST_CAUCE` (`0.10`); `PENDIENTE` no aplica (`valor_normalizado = 0.0`, `peso = 0.0`, `contribucion = 0.0`) y su peso se reasigna a `NIVEL_AMENAZA` (`0.30`).
- **`DESLIZAMIENTO`**: aplica `PENDIENTE` (`0.10`); `DIST_CAUCE` no aplica (`valor_normalizado = 0.0`, `peso = 0.0`, `contribucion = 0.0`) y su peso se reasigna a `NIVEL_AMENAZA` (`0.30`).
- **`INCENDIO`**: no aplica ninguno de los dos factores de sitio (`DIST_CAUCE = 0` y `PENDIENTE = 0`), y ambos pesos se reasignan a `NIVEL_AMENAZA` (`0.40` en total).

---

## 3. Niveles de riesgo

Los cortes son configurables en `civicsense.risk.thresholds`:

| Nivel | Rango de puntaje (por defecto) |
| :--- | :--- |
| `CRITICO` | `>= 75.00` |
| `ALTO` | `50.00` a `74.99` |
| `MEDIO` | `25.00` a `49.99` |
| `BAJO` | `< 25.00` |

---

## 4. Tratamiento de datos faltantes

Si falta un dato de entrada aplicable (valor `null`, cadena vacía, categoría no reconocida o `totalPersonas <= 0` en población vulnerable):

- No se lanza excepción.
- Se asigna un valor normalizado neutral de **`0.50`**.
- El factor se marca con **`"dato_faltante": true`** y `"valor_original": "No registrado"`.
- Los factores de sitio que no aplican al tipo de amenaza (por ejemplo `PENDIENTE` en `INUNDACION`) valen `0.0` y **no** se marcan como dato faltante.

---

## 5. Contrato de endpoints

Prefijo base: `/api/v1`

El perfil por defecto usa el sample limpio. Los ejemplos con `INM-0123` e `INM-0105` de las secciones 5.1 a 5.3 corresponden al perfil `risk-fixtures`. El detalle, el ranking y la explicación agregan `id_zona` y `construccion_nueva` a sus campos existentes.

> **Privacidad:** el plan y su resumen publican únicamente agregados por zona. El riesgo por inmueble, el ranking con factores y la explicación sustituyen el valor original de los factores socioeconómicos por «Reservado (uso interno)». Sus aportes y valores normalizados aún permiten inferir algunos atributos. Cuando exista autenticación, se deberán restringir por rol `GET /api/v1/inmuebles/{id}/riesgo`, `GET /api/v1/inmuebles/riesgo`, `GET /api/v1/inmuebles/{id}/riesgo/explicacion` y el detalle demográfico por inmueble de `GET /api/inmuebles.geojson`. El acceso al desglose queda para personal autorizado.

### 5.1 Consultar riesgo por inmueble

`GET /api/v1/inmuebles/{id}/riesgo`

#### Ejemplo de petición
```bash
curl -s http://localhost:8080/api/v1/inmuebles/INM-0123/riesgo
```

#### Ejemplo de respuesta (`200 OK`)
```json
{
  "id_inmueble": "INM-0123",
  "puntaje": 91.58,
  "nivel": "CRITICO",
  "version_pesos": "v1.0",
  "tipo_amenaza": "INUNDACION",
  "factores": [
    {
      "codigo": "NIVEL_AMENAZA",
      "nombre": "Nivel de amenaza",
      "grupo": "AMENAZA",
      "valor_original": "ALTA",
      "valor_normalizado": 1.0,
      "peso": 0.3,
      "contribucion": 30.0,
      "dato_faltante": false
    },
    {
      "codigo": "ESTADO_ESTRUCTURAL",
      "nombre": "Estado estructural",
      "grupo": "VULNERABILIDAD_FISICA",
      "valor_original": "MALO",
      "valor_normalizado": 1.0,
      "peso": 0.1,
      "contribucion": 10.0,
      "dato_faltante": false
    },
    {
      "codigo": "MATERIAL",
      "nombre": "Material de construcción",
      "grupo": "VULNERABILIDAD_FISICA",
      "valor_original": "PRECARIO",
      "valor_normalizado": 1.0,
      "peso": 0.1,
      "contribucion": 10.0,
      "dato_faltante": false
    },
    {
      "codigo": "POBLACION_VULNERABLE",
      "nombre": "Población vulnerable",
      "grupo": "VULNERABILIDAD_SOCIAL",
      "valor_original": "Reservado (uso interno)",
      "valor_normalizado": 0.6,
      "peso": 0.15,
      "contribucion": 9.0,
      "dato_faltante": false
    },
    {
      "codigo": "DIST_CAUCE",
      "nombre": "Distancia al cauce",
      "grupo": "AMENAZA",
      "valor_original": "35 m",
      "valor_normalizado": 0.8833,
      "peso": 0.1,
      "contribucion": 8.83,
      "dato_faltante": false
    },
    {
      "codigo": "PERSONAS_EXPUESTAS",
      "nombre": "Personas expuestas",
      "grupo": "EXPOSICION",
      "valor_original": "Reservado (uso interno)",
      "valor_normalizado": 0.875,
      "peso": 0.1,
      "contribucion": 8.75,
      "dato_faltante": false
    },
    {
      "codigo": "EVENTOS_PREVIOS",
      "nombre": "Eventos previos registrados",
      "grupo": "EXPOSICION",
      "valor_original": "3 eventos",
      "valor_normalizado": 1.0,
      "peso": 0.05,
      "contribucion": 5.0,
      "dato_faltante": false
    },
    {
      "codigo": "GRUPO_SISBEN",
      "nombre": "Grupo SISBÉN",
      "grupo": "VULNERABILIDAD_SOCIAL",
      "valor_original": "Reservado (uso interno)",
      "valor_normalizado": 1.0,
      "peso": 0.05,
      "contribucion": 5.0,
      "dato_faltante": false
    },
    {
      "codigo": "OCUPACION_INFORMAL",
      "nombre": "Ocupación informal",
      "grupo": "VULNERABILIDAD_FISICA",
      "valor_original": "Sí",
      "valor_normalizado": 1.0,
      "peso": 0.05,
      "contribucion": 5.0,
      "dato_faltante": false
    },
    {
      "codigo": "PENDIENTE",
      "nombre": "Pendiente del terreno",
      "grupo": "AMENAZA",
      "valor_original": "No aplica (INUNDACION)",
      "valor_normalizado": 0.0,
      "peso": 0.0,
      "contribucion": 0.0,
      "dato_faltante": false
    }
  ]
}
```

---

### 5.2 Lista priorizada y paginada de inmuebles

`GET /api/v1/inmuebles/riesgo`

#### Parámetros de consulta opcionales

| Parámetro | Tipo | Defecto | Descripción |
| :--- | :--- | :---: | :--- |
| `zona` | `String` | — | Filtra por `id_zona` o por la etiqueta de localidad `zona`, sin distinción de mayúsculas. |
| `barrio` | `String` | — | Filtra por barrio (coincidencia exacta sin distinción de mayúsculas). |
| `nivel` | `CRITICO \| ALTO \| MEDIO \| BAJO` | — | Filtra por nivel de riesgo calculado. |
| `amenaza` | `INUNDACION \| DESLIZAMIENTO \| INCENDIO` | — | Filtra por tipo de amenaza. |
| `page` | `int (>= 0)` | `0` | Índice de página (base 0). |
| `size` | `int (1..100)` | `20` | Tamaño de página. |

#### Ejemplo de petición
```bash
curl -s "http://localhost:8080/api/v1/inmuebles/riesgo?page=0&size=2"
```

#### Ejemplo de respuesta (`200 OK`)
```json
{
  "contenido": [
    {
      "posicion": 1,
      "id_inmueble": "INM-0105",
      "zona": "Suroccidente",
      "barrio": "El Bosque",
      "puntaje": 91.78,
      "nivel": "CRITICO",
      "version_pesos": "v1.0",
      "tipo_amenaza": "DESLIZAMIENTO",
      "factores": [ ... ]
    },
    {
      "posicion": 2,
      "id_inmueble": "INM-0123",
      "zona": "Riomar",
      "barrio": "Las Flores",
      "puntaje": 91.58,
      "nivel": "CRITICO",
      "version_pesos": "v1.0",
      "tipo_amenaza": "INUNDACION",
      "factores": [ ... ]
    }
  ],
  "pagina": 0,
  "tamano": 2,
  "total_elementos": 10,
  "total_paginas": 5
}
```

---

### 5.3 Explicación en lenguaje simple con QVAC (capa opcional)

`GET /api/v1/inmuebles/{id}/riesgo/explicacion`

Calcula el riesgo con `RiskCalculator` y envía únicamente el `nivel`, `tipo_amenaza` y los **3 factores de mayor contribución** a QVAC (si está habilitado) para generar 2 o 3 frases claras para el ciudadano. El resultado numérico nunca es modificado por el modelo; si QVAC está deshabilitado, no responde o excede `timeout-ms`, retorna una explicación de plantilla fija con `"origen_explicacion": "PLANTILLA"`.

#### Ejemplo de petición
```bash
curl -s http://localhost:8080/api/v1/inmuebles/INM-0123/riesgo/explicacion
```

#### Ejemplo de respuesta (`200 OK`, respaldo con plantilla)
```json
{
  "id_inmueble": "INM-0123",
  "puntaje": 91.58,
  "nivel": "CRITICO",
  "version_pesos": "v1.0",
  "tipo_amenaza": "INUNDACION",
  "factores": [ ... ],
  "explicacion": "Este inmueble presenta un nivel de riesgo CRITICO frente a amenaza de inundación. Los factores que más influyen en este resultado son: nivel de amenaza, estado estructural, material de construcción. Se recomienda atención prioritaria, seguimiento con las autoridades locales de gestión del riesgo y revisión preventiva inmediata.",
  "origen_explicacion": "PLANTILLA"
}
```

---

### 5.4 Respuestas de error

Todos los errores retornan una estructura JSON consistente:

- `404 Not Found` cuando el inmueble no existe:
```json
{
  "codigo": "INMUEBLE_NO_ENCONTRADO",
  "mensaje": "No se encontró el inmueble con identificador 'INM-9999'.",
  "timestamp": "2026-12-09T20:22:00Z"
}
```
- `400 Bad Request` ante parámetros inválidos (`PARAMETRO_INVALIDO`, `VALIDACION_FALLIDA`, `SOLICITUD_INVALIDA`).

---

## 6. Cómo cambiar pesos, cortes y versión

Edita `backend/src/main/resources/application.yml` bajo `civicsense.risk`:

```yaml
civicsense:
  risk:
    version: v1.1
    weights:
      nivel-amenaza: 0.20
      distancia-cauce: 0.10
      pendiente: 0.10
      material: 0.10
      estado-estructural: 0.10
      ocupacion-informal: 0.05
      poblacion-vulnerable: 0.15
      grupo-sisben: 0.05
      personas-expuestas: 0.10
      eventos-previos: 0.05
    thresholds:
      critico: 75.0
      alto: 50.0
      medio: 25.0
```

Reglas de validación al arranque (`RiskWeightsValidator`):
1. Cada peso debe estar entre `0.0` y `1.0`.
2. La suma decimal de los 10 pesos debe ser `1.0` para que la aplicación arranque.
3. Incrementa `civicsense.risk.version` al modificar pesos o cortes para mantener la trazabilidad.

## 7. Origen de datos

El backend carga al arrancar `inmuebles.csv` y `hogares.csv` del sample oficial sintético procesado por el ETL. La ruta se configura con `civicsense.risk.csv.directorio` en `application.yml` o con `CIVICSENSE_RISK_CSV_DIR`. Si está vacía, se busca `data-pipeline/data/processed/csv` desde el directorio de ejecución y sus padres. El perfil `risk-fixtures` activa los diez inmuebles de prueba en memoria. El [perfilado](../perfilado_calidad_datos.md) recoge las comprobaciones del diccionario del sample. Los encabezados siguientes corresponden al CSV limpio versionado.

| Columnas | Mapeo |
| --- | --- |
| `id_inmueble`, `id_zona`, `localidad`, `barrio` | Identificador del inmueble, agrupación territorial, etiqueta de localidad y nombre de barrio. Una localidad puede contener varias zonas. |
| `tipo_amenaza`, `nivel_amenaza` | `inundacion` → `INUNDACION`, `deslizamiento` → `DESLIZAMIENTO`, `incendio_forestal` → `INCENDIO`. Los niveles alta, media y baja conservan su significado. |
| `distancia_cauce_m`, `pendiente_terreno_pct` | Distancia en metros y pendiente en grados calculada como `toDegrees(atan(p / 100))`. Una celda vacía conserva el valor faltante. El calculador determina si el factor aplica según la amenaza. |
| `material_predominante` | Bloque/concreto → `SOLIDO`; Mixto → `MIXTO`; Madera, Materiales recuperados y Bahareque → `PRECARIO`; Sin dato → faltante. La equivalencia de Bahareque requiere validación técnica. |
| `estado_estructural`, `tipo_ocupacion` | Bueno, Regular y Malo mantienen sus categorías. Sin dato queda faltante. Informal se convierte en `true` y Formal en `false`. |
| `id_hogar`, `id_inmueble`, `num_personas`, `menores_5`, `adultos_mayores`, `personas_discapacidad` en hogares | Se suman los cuatro conteos sobre todos los hogares del inmueble. Se usa la suma de residentes como exposición de línea base. Los inmuebles sin hogar registrado tienen cero residentes y cero personas expuestas. El riesgo conserva su regla de dato faltante para la proporción vulnerable de un inmueble con cero residentes. |
| `grupo_sisben` en hogares | A1, B4 y otros subgrupos válidos se reducen a su primera letra. Se toma el grupo conocido más vulnerable en orden A, B, C, D. «Sin encuesta» queda faltante cuando ningún hogar tiene clasificación. |
| `eventos_previos`, `es_construccion_nueva_2026` | Se conserva el conteo de eventos y se expone `construccion_nueva` a partir de la marca limpia de 2026. La marca es informativa. |

El cargador valida identificadores únicos, referencias de hogares válidas y un único tipo de amenaza por `id_zona`. Los contactos, direcciones y demás datos de hogar quedan fuera del modelo de riesgo. Los cortes siguen en **25 / 50 / 75**.

## 8. Plan de intervención e impacto por zona

`GET /api/v1/plan` mantiene la lista de intervenciones. Agrupa por `id_zona` y conserva `zona` como etiqueta de localidad. Agrega `tipo_amenaza`, `barrios_cubiertos`, `medidas` con la cobertura por tratamiento, y los cuatro campos del escenario. El parámetro opcional `zona` acepta el ID o el nombre exacto de la localidad, sin distinguir mayúsculas. Un filtro desconocido devuelve `200 OK` con una lista vacía.

| Condición | Medida |
| --- | --- |
| Solo niveles medio o bajo | `COMUNICAR`. |
| Hay altos y cero críticos | `VIGILAR`. En incendio se incluye evaluación de la franja cortafuego. |
| Incendio con críticos | `VIGILAR` y evaluar el mantenimiento de la franja cortafuego. |
| Inundación con críticos | `MITIGAR`. En los críticos a la distancia configurada o menos del cauce se simula `REUBICAR` como medida específica. |
| Deslizamiento con proporción crítica suficiente y al menos un crítico informal | Se prioriza `REUBICAR` para los críticos informales y se simula `MITIGAR` en los demás críticos. |
| Otros deslizamientos con críticos | `MITIGAR`. |

La cobertura considera el nivel más grave de la zona. La proporción crítica se calcula sobre todos sus inmuebles. La población vulnerable cubierta estima la suma de menores de cinco años, personas mayores y personas con discapacidad, acotada por los residentes de cada inmueble. Las categorías pueden solaparse. El orden empieza en 1 y compara gravedad, mayor población vulnerable cubierta, puntaje máximo descendente e ID de zona ascendente.

### Supuestos del escenario

Configuración bajo `civicsense.risk.plan` en `application.yml`.

| Propiedad | Valor inicial | Uso |
| --- | --- | --- |
| `proporcion-criticos-deslizamiento` | `0.20` | Proporción mínima de inmuebles críticos de una zona de deslizamiento para evaluar reubicación de los críticos informales. |
| `distancia-reubicacion-cauce-metros` | `30.0` | Distancia máxima inclusiva para evaluar reubicación de inmuebles críticos por inundación. |
| `reduccion-mitigar` | `0.50` | Reduce a la mitad los aportes del grupo `AMENAZA` antes del redondeo. |
| `reduccion-reubicar` | `1.0` | Lleva a cero el aporte del grupo `EXPOSICION` en el escenario. El historial y los residentes originales se conservan como entrada de línea base. Una vivienda puede seguir crítica por sus demás factores. |
| `material-mejorado`, `estado-mejorado` | `SOLIDO`, `BUENO` | `MEJORAR` lleva los factores de material y estado al mejor valor configurado sin empeorar el existente. El motor admite este efecto y las reglas de selección actuales usan las medidas de la tabla anterior. |

`VIGILAR` y `COMUNICAR` conservan el puntaje. Se aplica una sola medida por inmueble en cada escenario. El mismo calculador reevalúa los aportes y aplica los mismos cortes. `criticos_antes` y `criticos_despues` cuentan inmuebles aún críticos en cada escenario. `personas_antes` y `personas_despues` cuentan sus residentes de línea base. Estas cifras son proyecciones del modelo. Los efectos, los umbrales y el alcance necesitan validación con el equipo y los mentores.

`GET /api/v1/plan/resumen` suma los cuatro indicadores y devuelve `zonas`, `reduccion_criticos` y `reduccion_personas`. Conserva el filtro `zona` de la lista. Los costos por zona quedan pendientes porque el catálogo de costos mezcla viviendas, hectáreas y metros lineales, y el plan requiere las cantidades de obra asociadas.

```sh
curl -s "http://localhost:8080/api/v1/plan?zona=ZI-01"
curl -s "http://localhost:8080/api/v1/plan/resumen"
curl -s "http://localhost:8080/api/v1/inmuebles/riesgo?zona=ZI-01&size=2"
```

Con los valores iniciales y el sample limpio versionado, el ranking clasifica 7 inmuebles como bajos, 308 como medios, 511 como altos y 84 como críticos. El resumen del escenario es:

```json
{
  "zonas": 14,
  "criticos_antes": 84,
  "criticos_despues": 5,
  "personas_antes": 528,
  "personas_despues": 26,
  "reduccion_criticos": 79,
  "reduccion_personas": 502
}
```
