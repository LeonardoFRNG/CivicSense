# Data Pipeline — CivicSense (`Territorio Previene`)

Pipeline en **PySpark** encargado de ingerir, limpiar, tipar, validar y exportar los datasets del reto **Territorio Previene** para que puedan ser consumidos por el backend (`backend/`), la base de datos (`database/`) y el modelo de clasificación de riesgo.

## Estructura esperada

```text
data-pipeline/
├── README.md
├── requirements.txt
├── limpiar_datos_pyspark.py     # Script principal de limpieza y validación
└── data/
    ├── raw/                     # CSV originales del sample (ignorado por Git)
    └── processed/               # Salida limpia generada por PySpark
        ├── csv/                 # Un archivo CSV UTF-8 por tabla
        ├── parquet/             # Tablas tipadas en formato Parquet
        ├── reporte_calidad.json # Reporte estructurado antes vs. después
        └── reporte_calidad.md   # Resumen legible en Markdown para PR/jurado
```

> `data-pipeline/data/raw/` está excluido en el `.gitignore` raíz para evitar versionar datos crudos.

## Requisitos previos

- **Java 17 o 21** (`java -version`)
- **Python 3.10 – 3.12** (o [`uv`](https://docs.astral.sh/uv/))

## Instalación y ejecución

### Opción 1: con `uv` (recomendado, no requiere instalar globalmente)

```bash
cd data-pipeline
uv run --python 3.12 --with-requirements requirements.txt python limpiar_datos_pyspark.py
```

### Opción 2: con entorno virtual tradicional (`venv` + `pip`)

```bash
cd data-pipeline
python3.12 -m venv .venv
source .venv/bin/activate
pip install -r requirements.txt

python limpiar_datos_pyspark.py
```

*(Por defecto lee desde `./data/raw` y escribe en `./data/processed`, aunque puedes sobrescribir ambos con `--input-dir` y `--output-dir`.)*

### Parámetros disponibles

| Argumento | Descripción |
| --- | --- |
| `--input-dir` | Carpeta con los archivos CSV crudos del sample (`inmuebles.csv`, `hogares.csv`, `eventos_historicos.csv`, `estaciones_lluvia.csv`, `lluvia_horaria_sep2026.csv`, `costos_referencia.csv`). |
| `--output-dir` | Carpeta destino donde se generan `csv/` y `parquet/`. |
| `--no-csv` | Opcional. Exporta únicamente en formato Parquet. |

## Reglas de limpieza aplicadas

Todas las transformaciones se ejecutan de forma distribuida en PySpark sin modificar los archivos originales:

1. **Deduplicación (`inmuebles.csv`)**: elimina los **5 registros duplicados** por `id_inmueble` (`915 -> 910` inmuebles únicos) y ordena la tabla.
2. **Corrección de coordenadas invertidas**: detecta dinámicamente los **3 inmuebles** con `latitud < 0` y `longitud > 0`, intercambia sus coordenadas a WGS84 válido y agrega la bandera `coord_corregida`.
3. **Normalización de `barrio`**: unifica los **6 barrios en MAYÚSCULAS** contra la forma canónica ya presente en el dataset (respetando tildes y preposiciones como `"del"`), con la bandera `barrio_normalizado`.
4. **Tratamiento diferenciado de valores vacíos**:
   - **Vacíos anómalos imputados (37 total)**: `estado_estructural` (22) y `material_predominante` (15) se imputan como `"Sin dato"` conservando trazabilidad en `estado_estructural_faltante` y `material_predominante_faltante`.
   - **Nulos válidos de negocio preservados**: `codigo_predial` y `avaluo_catastral_cop` en predios con `tipo_ocupacion = "Informal"` (380), distancias/muros que solo aplican a su tipo de amenaza, `fecha_ultimo_evento` cuando `eventos_previos = 0` y `fecha_ultima_visita` en predios nunca visitados.
5. **Banderas analíticas**:
   - `es_construccion_nueva_2026`: marca las **41 construcciones nuevas de 2026** en zona de amenaza.
   - `sin_visita_tecnica`: marca los **290 inmuebles** sin visita técnica registrada.
6. **Tipado y ordenamiento global**: normaliza fechas (`yyyy-MM-dd`), timestamps (`yyyy-MM-dd HH:mm`), booleanos y enteros/decimales en las 6 tablas CSV.

## Validaciones automáticas

Antes de exportar, el script verifica (y detiene la ejecución si alguna falla):
- Unicidad de llaves primarias (`id_inmueble`, `id_hogar`, `id_evento`, `id_estacion`).
- Integridad referencial (`hogares -> inmuebles` y `lluvia_horaria_sep2026 -> estaciones_lluvia`).
- Consistencia exacta de sumas demográficas entre `hogares` e `inmuebles` (`num_hogares`, `num_personas`, `menores_5`, `adultos_mayores`, `personas_discapacidad`).
- Coordenadas dentro de rango geográfico válido, 0 barrios en mayúsculas, 0 lluvias negativas y cumplimiento de reglas de negocio.

## Privacidad (Ley 1581 de 2012)

- La tabla `hogares` se mantiene separada de `inmuebles` para soportar control de acceso por rol (funcionario vs. vista pública agregada).
- El campo `acepta_notificaciones` queda tipado como booleano para filtrar cualquier comunicación dirigida a hogares.
