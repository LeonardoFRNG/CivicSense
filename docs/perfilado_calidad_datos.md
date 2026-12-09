# Perfilado del Sample y Calidad de Datos — CivicSense (`KAN-11`)

Documento de perfilado exploratorio del sample oficial sintético del reto **Territorio Previene** (Hackatón Territorios Inteligentes). Sirve de base directa para el ETL reproducible en PySpark (`KAN-12`) y el diseño del modelo explicable de riesgo (`KAN-14`).

## 1. Inventario de archivos del sample

| Archivo | Filas crudas | Columnas | Llave primaria | Estado general |
| --- | ---: | ---: | --- | --- |
| `inmuebles.csv` | 915 *(910 únicos)* | 33 | `id_inmueble` | **Contiene los errores intencionales del reto** |
| `hogares.csv` | 1.220 | 13 | `id_hogar` | Limpio (0 duplicados, 0 vacíos) |
| `eventos_historicos.csv` | 140 | 13 | `id_evento` | Limpio (2015-05-03 a 2026-12-13; ordenado por `fecha`) |
| `estaciones_lluvia.csv` | 4 | 5 | `id_estacion` | Limpio |
| `lluvia_horaria_sep2026.csv` | 2.880 | 3 | `(id_estacion, fecha_hora)` | Limpio (720 h × 4 estaciones, sin negativos) |
| `costos_referencia.csv` | 8 | 3 | `intervencion` | Limpio |
| `zonas_amenaza.geojson` | 35 elementos | — | `id_zona` | 14 zonas (28 polígonos alta/media + 7 cauces `LineString`), WGS84 (`EPSG:4326`) |

## 2. Hallazgos de calidad en `inmuebles.csv` (errores y anomalías)

| Categoría | Conteo | Detalle exacto detectado | Tratamiento definido para ETL (`KAN-12`) |
| --- | ---: | --- | --- |
| **Duplicados exactos** | **5** | Filas 912–916: `INM-00210`, `INM-00122`, `INM-00739`, `INM-00033`, `INM-00307` | Eliminar con `dropDuplicates(["id_inmueble"])` → 910 únicos |
| **Coordenadas invertidas** | **3** | `INM-00067` (fila 68), `INM-00142` (fila 143), `INM-00259` (fila 260): `-74.x` en `latitud` y `10.9x` en `longitud` | Detectar `lat < 0` y `lon > 0`, intercambiar y marcar `coord_corregida = True` |
| **Barrios en MAYÚSCULAS** | **6** | `LA ESPERANZA` (2: `INM-00020`, `INM-00083`), `VILLA DEL SOL` (`INM-00045`), `VILLA PARAÍSO` (`INM-00296`), `ALTO BONITO` (`INM-00483`), `LOMA VERDE` (`INM-00590`) | Normalizar a la forma canónica (respetando tildes y `"del"`) y marcar `barrio_normalizado = True` |
| **Vacíos en `estado_estructural`** | **22** | Sin categoría asignada | Imputar como `"Sin dato"` + bandera `estado_estructural_faltante = True` |
| **Vacíos en `material_predominante`** | **15** | Sin categoría asignada | Imputar como `"Sin dato"` + bandera `material_predominante_faltante = True` |
| **Total faltantes anómalos** | **37** | `22 + 15` (sin ocultar incertidumbre) | Trazabilidad explícita para ponderación conservadora en `KAN-14` |
| **Construcciones nuevas (2026)** | **41** | `anio_construccion_aprox = 2026`: **41/41 son informales**, **30/41 sin visita técnica**, **21/41 en amenaza alta** | Conservar y marcar `es_construccion_nueva_2026 = True` (insumo clave de prevención/bonus) |

## 3. Nulos válidos de negocio (verificados contra diccionario)

Todos los demás vacíos en `inmuebles.csv` cumplen al **100 %** las reglas del diccionario (0 violaciones) y **NO deben imputarse ni eliminarse**:

- `codigo_predial` y `avaluo_catastral_cop`: vacíos exactamente en los **380** inmuebles de `tipo_ocupacion = "Informal"` (0 formales sin código).
- `distancia_cauce_m`: informado solo en zonas de `inundacion` (480 únicos).
- `distancia_vegetacion_m`: informado solo en zonas de `incendio_forestal` (90 únicos).
- `tiene_muro_contencion`: informado solo en zonas de `deslizamiento` (340 únicos).
- `fecha_ultimo_evento`: vacío únicamente cuando `eventos_previos = 0`.
- `fecha_ultima_visita`: vacío en **290** inmuebles únicos que nunca han recibido visita técnica (`sin_visita_tecnica = True`).

## 4. Integridad referencial y consistencia demográfica

- **Llaves foráneas:** 100 % válidas (`hogares.id_inmueble ⊆ inmuebles.id_inmueble`, `inmuebles.id_zona` y `eventos_historicos.id_zona ⊆ zonas_amenaza.id_zona`, `lluvia_horaria_sep2026.id_estacion ⊆ estaciones_lluvia.id_estacion`).
- **Consistencia `hogares` ↔ `inmuebles`:** 0 descuadres en `num_hogares`, `num_personas`, `menores_5`, `adultos_mayores` y `personas_discapacidad`.
- **Inmuebles sin hogares:** 23 registros, todos de `uso = "Comercial"` (consistente).

## 5. Perfil demográfico y de exposición (910 inmuebles únicos)

- **Población total:** **4.560 personas** en **1.220 hogares** (`865` menores de 5 años, `431` adultos mayores, `85` personas con discapacidad).
- **Uso del inmueble:** `Residencial` (780), `Mixto` (107), `Comercial` (23).
- **Tipo de ocupación:** `Formal` (530 · 58,2 %), `Informal` (380 · 41,8 %).
- **Distribución por amenaza y nivel:**
  - `inundacion` (480): alta 269, media 175, baja 36
  - `deslizamiento` (340): alta 77, media 168, baja 95
  - `incendio_forestal` (90): alta 16, media 54, baja 20
- **Vulnerabilidad social (`hogares.csv`):**
  - SISBÉN: `A` (373), `B` (485), `C` (271), `D` (48), `Sin encuesta` (43).
  - Tenencia: `Posesión sin título` (446), `Propia` (415), `Arriendo` (294), `Familiar/cedida` (65).
- **Privacidad (Ley 1581 de 2012):** `992` hogares (81,3 %) tienen `acepta_notificaciones = True` y `228` (18,7 %) tienen `False`. Los canales preferidos son WhatsApp (654), Llamada (206), Visita presencial (191) y SMS (169).
