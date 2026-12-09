#!/usr/bin/env python3
"""
Pipeline de limpieza y validación de datos en PySpark
Reto "Territorio Previene" — Hackatón Territorios Inteligentes

Limpia, tipa, valida y exporta los CSV del reto sin modificar los archivos
originales. Maneja explícitamente los errores detectados en `inmuebles.csv`:
  - 5 filas duplicadas exactas por `id_inmueble`
  - 3 inmuebles con `latitud` y `longitud` invertidas
  - 6 barrios escritos en MAYÚSCULAS
  - Vacíos anómalos en `estado_estructural` (22) y `material_predominante` (15)
  - Preserva los nulos válidos de negocio (predios informales, campos por tipo de amenaza)
  - Marca construcciones nuevas de 2026 y predios sin visita técnica

Uso:
  python3 limpiar_datos_pyspark.py
  python3 limpiar_datos_pyspark.py --input-dir ./data/raw --output-dir ./data/processed
  spark-submit limpiar_datos_pyspark.py --no-csv
"""

from __future__ import annotations

import argparse
import json
import shutil
from datetime import datetime, timezone
from pathlib import Path
from typing import Any, Dict, Tuple

from pyspark.sql import DataFrame, SparkSession
from pyspark.sql import functions as F
from pyspark.sql.window import Window


BASE_DIR = Path(__file__).resolve().parent
DEFAULT_INPUT_DIR = BASE_DIR / "data" / "raw"
DEFAULT_OUTPUT_DIR = BASE_DIR / "data" / "processed"


def build_spark(app_name: str = "TerritorioPrevieneLimpieza") -> SparkSession:
    """Inicializa una SparkSession local configurada para UTF-8 y fechas ISO."""
    spark = (
        SparkSession.builder.appName(app_name)
        .master("local[*]")
        .config("spark.sql.shuffle.partitions", "4")
        .config("spark.sql.session.timeZone", "America/Bogota")
        .config("spark.sql.legacy.timeParserPolicy", "CORRECTED")
        .getOrCreate()
    )
    spark.sparkContext.setLogLevel("WARN")
    return spark


def read_raw_csv(spark: SparkSession, path: Path) -> DataFrame:
    """
    Lee un CSV UTF-8 como texto, elimina espacios sobrantes en cada columna
    y convierte cadenas vacías ("") en NULL para un tipado seguro.
    """
    if not path.exists():
        raise FileNotFoundError(f"No se encontró el archivo de entrada: {path}")

    df = (
        spark.read.option("header", True)
        .option("encoding", "UTF-8")
        .option("quote", '"')
        .option("escape", '"')
        .csv(str(path))
    )

    cleaned_cols = [
        F.when(F.trim(F.col(c)) == "", F.lit(None))
        .otherwise(F.trim(F.col(c)))
        .alias(c)
        for c in df.columns
    ]
    return df.select(*cleaned_cols)


def parse_bool(col_name: str) -> F.Column:
    """Convierte texto booleano ('True'/'False') a BooleanType sin errores."""
    low = F.lower(F.col(col_name))
    return (
        F.when(low == "true", F.lit(True))
        .when(low == "false", F.lit(False))
        .otherwise(F.lit(None).cast("boolean"))
    )


def clean_inmuebles(df_raw: DataFrame) -> Tuple[DataFrame, Dict[str, int]]:
    """Aplica tipado y todas las reglas de limpieza específicas de `inmuebles.csv`."""
    raw_count = df_raw.count()

    # 1. Tipado explícito (las columnas con ".0" se convierten vía double -> int/long)
    df = (
        df_raw.withColumn("latitud", F.col("latitud").cast("double"))
        .withColumn("longitud", F.col("longitud").cast("double"))
        .withColumn(
            "distancia_cauce_m",
            F.col("distancia_cauce_m").cast("double").cast("int"),
        )
        .withColumn(
            "distancia_vegetacion_m",
            F.col("distancia_vegetacion_m").cast("double").cast("int"),
        )
        .withColumn("pendiente_terreno_pct", F.col("pendiente_terreno_pct").cast("double"))
        .withColumn("estrato", F.col("estrato").cast("int"))
        .withColumn("num_pisos", F.col("num_pisos").cast("int"))
        .withColumn("anio_construccion_aprox", F.col("anio_construccion_aprox").cast("int"))
        .withColumn("area_construida_m2", F.col("area_construida_m2").cast("int"))
        .withColumn("tiene_alcantarillado", parse_bool("tiene_alcantarillado"))
        .withColumn("tiene_muro_contencion", parse_bool("tiene_muro_contencion"))
        .withColumn("eventos_previos", F.col("eventos_previos").cast("int"))
        .withColumn("fecha_ultimo_evento", F.to_date(F.col("fecha_ultimo_evento"), "yyyy-MM-dd"))
        .withColumn("num_hogares", F.col("num_hogares").cast("int"))
        .withColumn("num_personas", F.col("num_personas").cast("int"))
        .withColumn("menores_5", F.col("menores_5").cast("int"))
        .withColumn("adultos_mayores", F.col("adultos_mayores").cast("int"))
        .withColumn("personas_discapacidad", F.col("personas_discapacidad").cast("int"))
        .withColumn(
            "avaluo_catastral_cop",
            F.col("avaluo_catastral_cop").cast("double").cast("long"),
        )
        .withColumn("fecha_ultima_visita", F.to_date(F.col("fecha_ultima_visita"), "yyyy-MM-dd"))
    )

    # 2. Eliminar duplicados por llave primaria `id_inmueble`
    df = df.dropDuplicates(["id_inmueble"])
    dedup_count = df.count()
    duplicados_eliminados = raw_count - dedup_count

    # 3. Detectar e intercambiar coordenadas invertidas (lat < 0 y lon > 0 en Colombia)
    coord_invertida = (F.col("latitud") < 0) & (F.col("longitud") > 0)
    df = (
        df.withColumn("coord_corregida", coord_invertida)
        .withColumn("_lat_orig", F.col("latitud"))
        .withColumn("_lon_orig", F.col("longitud"))
        .withColumn(
            "latitud",
            F.when(F.col("coord_corregida"), F.col("_lon_orig")).otherwise(F.col("_lat_orig")),
        )
        .withColumn(
            "longitud",
            F.when(F.col("coord_corregida"), F.col("_lat_orig")).otherwise(F.col("_lon_orig")),
        )
        .drop("_lat_orig", "_lon_orig")
    )

    # 4. Normalizar barrios en MAYÚSCULAS usando la forma canónica ya presente en el dataset
    #    (evita dañar preposiciones como "del" o tildes como "Paraíso")
    w_canon = Window.partitionBy("barrio_lower").orderBy(F.desc("freq"), F.asc("barrio"))
    barrio_canon = (
        df.filter(F.col("barrio").isNotNull() & (F.col("barrio") != F.upper(F.col("barrio"))))
        .withColumn("barrio_lower", F.lower(F.col("barrio")))
        .groupBy("barrio_lower", "barrio")
        .agg(F.count("*").alias("freq"))
        .withColumn("rn", F.row_number().over(w_canon))
        .filter(F.col("rn") == 1)
        .select("barrio_lower", F.col("barrio").alias("barrio_canon"))
    )

    df = (
        df.withColumn("_barrio_orig", F.col("barrio"))
        .withColumn("barrio_lower", F.lower(F.col("barrio")))
        .join(F.broadcast(barrio_canon), on="barrio_lower", how="left")
        .withColumn("barrio", F.coalesce(F.col("barrio_canon"), F.col("_barrio_orig")))
        .withColumn("barrio_normalizado", F.col("barrio") != F.col("_barrio_orig"))
        .drop("barrio_lower", "barrio_canon", "_barrio_orig")
    )

    # 5. Imputar nulos anómalos con trazabilidad; preservar nulos válidos de negocio
    df = (
        df.withColumn("estado_estructural_faltante", F.col("estado_estructural").isNull())
        .withColumn("material_predominante_faltante", F.col("material_predominante").isNull())
        .withColumn(
            "estado_estructural",
            F.coalesce(F.col("estado_estructural"), F.lit("Sin dato")),
        )
        .withColumn(
            "material_predominante",
            F.coalesce(F.col("material_predominante"), F.lit("Sin dato")),
        )
    )

    # 6. Banderas analíticas de negocio (sin eliminar registros)
    df = (
        df.withColumn("es_construccion_nueva_2026", F.col("anio_construccion_aprox") == 2026)
        .withColumn("sin_visita_tecnica", F.col("fecha_ultima_visita").isNull())
        .orderBy("id_inmueble")
        .cache()
    )

    agg = df.agg(
        F.sum(F.col("coord_corregida").cast("int")).alias("coords"),
        F.sum(F.col("barrio_normalizado").cast("int")).alias("barrios"),
        F.sum(F.col("estado_estructural_faltante").cast("int")).alias("est_imp"),
        F.sum(F.col("material_predominante_faltante").cast("int")).alias("mat_imp"),
        F.sum(F.col("es_construccion_nueva_2026").cast("int")).alias("nuevas_2026"),
        F.sum(F.col("sin_visita_tecnica").cast("int")).alias("sin_visita"),
        F.sum(F.col("codigo_predial").isNull().cast("int")).alias("informales_sin_cod"),
    ).collect()[0]

    metrics = {
        "inmuebles_raw": raw_count,
        "inmuebles_clean": dedup_count,
        "duplicados_eliminados": duplicados_eliminados,
        "coordenadas_corregidas": int(agg["coords"] or 0),
        "barrios_normalizados": int(agg["barrios"] or 0),
        "estado_estructural_imputados": int(agg["est_imp"] or 0),
        "material_predominante_imputados": int(agg["mat_imp"] or 0),
        "construcciones_nuevas_2026": int(agg["nuevas_2026"] or 0),
        "sin_visita_tecnica": int(agg["sin_visita"] or 0),
        "informales_sin_codigo_predial_preservados": int(agg["informales_sin_cod"] or 0),
    }
    return df, metrics


def clean_hogares(df_raw: DataFrame) -> DataFrame:
    """Limpia y tipa `hogares.csv`."""
    return (
        df_raw.withColumn("num_personas", F.col("num_personas").cast("int"))
        .withColumn("menores_5", F.col("menores_5").cast("int"))
        .withColumn("adultos_mayores", F.col("adultos_mayores").cast("int"))
        .withColumn("personas_discapacidad", F.col("personas_discapacidad").cast("int"))
        .withColumn("acepta_notificaciones", parse_bool("acepta_notificaciones"))
        .dropDuplicates(["id_hogar"])
        .orderBy("id_hogar")
    )


def clean_eventos(df_raw: DataFrame) -> DataFrame:
    """Limpia, tipa y ordena `eventos_historicos.csv` por fecha e id_evento."""
    return (
        df_raw.withColumn("fecha", F.to_date(F.col("fecha"), "yyyy-MM-dd"))
        .withColumn("latitud", F.col("latitud").cast("double"))
        .withColumn("longitud", F.col("longitud").cast("double"))
        .withColumn("lluvia_mm_24h", F.col("lluvia_mm_24h").cast("double"))
        .withColumn("viviendas_afectadas", F.col("viviendas_afectadas").cast("int"))
        .withColumn("viviendas_destruidas", F.col("viviendas_destruidas").cast("int"))
        .withColumn("personas_afectadas", F.col("personas_afectadas").cast("int"))
        .withColumn("personas_heridas", F.col("personas_heridas").cast("int"))
        .dropDuplicates(["id_evento"])
        .orderBy("fecha", "id_evento")
    )


def clean_estaciones(df_raw: DataFrame) -> DataFrame:
    """Limpia y tipa `estaciones_lluvia.csv`."""
    return (
        df_raw.withColumn("latitud", F.col("latitud").cast("double"))
        .withColumn("longitud", F.col("longitud").cast("double"))
        .dropDuplicates(["id_estacion"])
        .orderBy("id_estacion")
    )


def clean_lluvia(df_raw: DataFrame) -> DataFrame:
    """Limpia y tipa `lluvia_horaria_sep2026.csv`."""
    return (
        df_raw.withColumn(
            "fecha_hora", F.to_timestamp(F.col("fecha_hora"), "yyyy-MM-dd HH:mm")
        )
        .withColumn("lluvia_mm", F.col("lluvia_mm").cast("double"))
        .dropDuplicates(["id_estacion", "fecha_hora"])
        .orderBy("id_estacion", "fecha_hora")
    )


def clean_costos(df_raw: DataFrame) -> DataFrame:
    """Limpia y tipa `costos_referencia.csv`."""
    return (
        df_raw.withColumn(
            "costo_referencia_cop",
            F.col("costo_referencia_cop").cast("double").cast("long"),
        )
        .dropDuplicates(["intervencion"])
        .orderBy("intervencion")
    )


def validate_datasets(
    tables: Dict[str, DataFrame],
    raw_counts: Dict[str, int],
    metrics: Dict[str, int],
) -> Dict[str, Any]:
    """Ejecuta validaciones de unicidad, integridad referencial, rangos y reglas de negocio."""
    inm = tables["inmuebles"]
    hog = tables["hogares"]
    evt = tables["eventos_historicos"]
    est = tables["estaciones_lluvia"]
    llu = tables["lluvia_horaria_sep2026"]

    # 1. Unicidad de llaves primarias
    pk_checks = [
        ("inmuebles", inm, "id_inmueble"),
        ("hogares", hog, "id_hogar"),
        ("eventos_historicos", evt, "id_evento"),
        ("estaciones_lluvia", est, "id_estacion"),
    ]
    for name, df, pk in pk_checks:
        total = df.count()
        distinct = df.select(pk).distinct().count()
        assert total == distinct, f"[{name}] Llave primaria '{pk}' no es única ({total} vs {distinct})"

    # 2. Integridad referencial
    hog_huerfanos = hog.join(inm.select("id_inmueble"), on="id_inmueble", how="left_anti").count()
    assert hog_huerfanos == 0, f"Hay {hog_huerfanos} hogares con id_inmueble inexistente"

    llu_huerfanas = llu.join(est.select("id_estacion"), on="id_estacion", how="left_anti").count()
    assert llu_huerfanas == 0, f"Hay {llu_huerfanas} lecturas de lluvia con id_estacion inexistente"

    # 3. Validaciones específicas de inmuebles limpios
    coords_fuera = inm.filter(
        (F.col("latitud") < 5.0)
        | (F.col("latitud") > 15.0)
        | (F.col("longitud") < -80.0)
        | (F.col("longitud") > -70.0)
    ).count()
    assert coords_fuera == 0, f"Quedan {coords_fuera} inmuebles con coordenadas fuera de rango"

    barrios_mayus = inm.filter(F.col("barrio") == F.upper(F.col("barrio"))).count()
    assert barrios_mayus == 0, f"Quedan {barrios_mayus} barrios en MAYÚSCULAS"

    nulos_imputados = inm.filter(
        F.col("estado_estructural").isNull() | F.col("material_predominante").isNull()
    ).count()
    assert nulos_imputados == 0, "Quedan nulos en estado_estructural o material_predominante"

    # 4. Consistencia agregada entre inmuebles y hogares
    hog_agg = hog.groupBy("id_inmueble").agg(
        F.count("*").alias("_h_num_hogares"),
        F.sum("num_personas").alias("_h_num_personas"),
        F.sum("menores_5").alias("_h_menores_5"),
        F.sum("adultos_mayores").alias("_h_adultos_mayores"),
        F.sum("personas_discapacidad").alias("_h_discapacidad"),
    )
    comp = (
        inm.join(hog_agg, on="id_inmueble", how="left")
        .fillna(
            0,
            subset=[
                "_h_num_hogares",
                "_h_num_personas",
                "_h_menores_5",
                "_h_adultos_mayores",
                "_h_discapacidad",
            ],
        )
    )
    descuadres = comp.filter(
        (F.col("num_hogares") != F.col("_h_num_hogares"))
        | (F.col("num_personas") != F.col("_h_num_personas"))
        | (F.col("menores_5") != F.col("_h_menores_5"))
        | (F.col("adultos_mayores") != F.col("_h_adultos_mayores"))
        | (F.col("personas_discapacidad") != F.col("_h_discapacidad"))
    ).count()
    assert descuadres == 0, f"Hay {descuadres} inmuebles cuyas sumas no cuadran con hogares"

    sin_hogar_no_comercial = inm.filter(
        (F.col("num_hogares") == 0) & (F.col("uso") != "Comercial")
    ).count()
    assert sin_hogar_no_comercial == 0, (
        f"Hay {sin_hogar_no_comercial} inmuebles no comerciales con 0 hogares"
    )

    # 5. Rangos de lluvia y conteos en hogares
    lluvia_neg = llu.filter(F.col("lluvia_mm").isNull() | (F.col("lluvia_mm") < 0)).count()
    assert lluvia_neg == 0, f"Hay {lluvia_neg} registros con lluvia_mm negativa o nula"

    hog_invalidos = hog.filter(
        (F.col("num_personas") <= 0)
        | (F.col("menores_5") < 0)
        | (F.col("adultos_mayores") < 0)
        | (F.col("personas_discapacidad") < 0)
        | ((F.col("menores_5") + F.col("adultos_mayores")) > F.col("num_personas"))
        | (F.col("personas_discapacidad") > F.col("num_personas"))
    ).count()
    assert hog_invalidos == 0, f"Hay {hog_invalidos} hogares con conteos inconsistentes"

    # Construir reporte estructurado antes/después
    tablas_resumen: Dict[str, Dict[str, int]] = {}
    for name, df in tables.items():
        antes = raw_counts[name]
        despues = metrics["inmuebles_clean"] if name == "inmuebles" else df.count()
        tablas_resumen[name] = {
            "filas_antes": antes,
            "filas_despues": despues,
            "duplicados_eliminados": antes - despues,
        }

    report: Dict[str, Any] = {
        "generado_utc": datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
        "tablas": tablas_resumen,
        "limpieza_inmuebles": {
            "duplicados_eliminados": metrics["duplicados_eliminados"],
            "coordenadas_invertidas_corregidas": metrics["coordenadas_corregidas"],
            "barrios_normalizados": metrics["barrios_normalizados"],
            "estado_estructural_imputados_sin_dato": metrics["estado_estructural_imputados"],
            "material_predominante_imputados_sin_dato": metrics["material_predominante_imputados"],
            "total_faltantes_anomalos_tratados": (
                metrics["estado_estructural_imputados"]
                + metrics["material_predominante_imputados"]
            ),
            "nulos_validos_informales_preservados": metrics[
                "informales_sin_codigo_predial_preservados"
            ],
            "construcciones_nuevas_2026_marcadas": metrics["construcciones_nuevas_2026"],
            "inmuebles_sin_visita_tecnica_marcados": metrics["sin_visita_tecnica"],
        },
        "validaciones": {
            "llaves_primarias_unicas": True,
            "integridad_referencial_hogares_inmuebles": True,
            "integridad_referencial_lluvia_estaciones": True,
            "coordenadas_en_rango_valido": True,
            "barrios_sin_mayusculas_inconsistentes": True,
            "sin_nulos_en_estado_y_material": True,
            "consistencia_sumas_hogares_inmuebles": True,
            "inmuebles_sin_hogar_solo_comercial": True,
            "lluvia_sin_valores_negativos": True,
            "hogares_conteos_consistentes": True,
        },
    }

    # Reporte resumen en consola
    print("\n" + "=" * 68)
    print("REPORTE DE LIMPIEZA Y VALIDACIÓN — TERRITORIO PREVIENE (PySpark)")
    print("=" * 68)
    print(f"  inmuebles (entrada -> salida)     : {metrics['inmuebles_raw']} -> {metrics['inmuebles_clean']}")
    print(f"    - Duplicados eliminados         : {metrics['duplicados_eliminados']}")
    print(f"    - Coordenadas invertidas fijadas: {metrics['coordenadas_corregidas']}")
    print(f"    - Barrios normalizados          : {metrics['barrios_normalizados']}")
    print(f"    - estado_estructural imputados  : {metrics['estado_estructural_imputados']}")
    print(f"    - material_predominante imput.  : {metrics['material_predominante_imputados']}")
    print(f"    - Construcciones nuevas (2026)  : {metrics['construcciones_nuevas_2026']}")
    print(f"    - Inmuebles sin visita técnica  : {metrics['sin_visita_tecnica']}")
    print("-" * 68)
    for name, info in tablas_resumen.items():
        if name != "inmuebles":
            print(f"  {name:<34}: {info['filas_antes']} -> {info['filas_despues']} filas")
    print("-" * 68)
    print("  Validaciones de integridad y negocio: TODAS APROBADAS")
    print("=" * 68 + "\n")

    return report


def save_quality_report(report: Dict[str, Any], output_dir: Path) -> None:
    """Persiste el reporte antes/después en JSON y Markdown dentro de `output_dir`."""
    output_dir.mkdir(parents=True, exist_ok=True)
    json_path = output_dir / "reporte_calidad.json"
    md_path = output_dir / "reporte_calidad.md"

    json_path.write_text(
        json.dumps(report, indent=2, ensure_ascii=False) + "\n",
        encoding="utf-8",
    )

    limp = report["limpieza_inmuebles"]
    md_lines = [
        "# Reporte de Calidad de Datos — Antes vs. Después (PySpark ETL)",
        "",
        f"- **Generado (UTC):** `{report['generado_utc']}`",
        "- **Estado de validaciones:** Todas aprobadas",
        "",
        "## Conteo por tabla (antes vs. después)",
        "",
        "| Tabla | Filas antes | Filas después | Duplicados eliminados |",
        "| --- | ---: | ---: | ---: |",
    ]
    for name, info in report["tablas"].items():
        md_lines.append(
            f"| `{name}` | {info['filas_antes']} | {info['filas_despues']} | {info['duplicados_eliminados']} |"
        )

    md_lines.extend(
        [
            "",
            "## Correcciones y trazabilidad aplicada en `inmuebles`",
            "",
            "| Regla aplicada | Registros | Detalle / Incertidumbre preservada |",
            "| --- | ---: | --- |",
            f"| Duplicados eliminados por `id_inmueble` | {limp['duplicados_eliminados']} | Se conservó 1 registro único por inmueble |",
            f"| Coordenadas invertidas corregidas | {limp['coordenadas_invertidas_corregidas']} | Intercambio lat/lon marcado en `coord_corregida` |",
            f"| Barrios en MAYÚSCULAS normalizados | {limp['barrios_normalizados']} | Forma canónica marcada en `barrio_normalizado` |",
            f"| `estado_estructural` faltante | {limp['estado_estructural_imputados_sin_dato']} | Imputado como `\"Sin dato\"` + bandera `estado_estructural_faltante` |",
            f"| `material_predominante` faltante | {limp['material_predominante_imputados_sin_dato']} | Imputado como `\"Sin dato\"` + bandera `material_predominante_faltante` |",
            f"| Predios informales sin código predial | {limp['nulos_validos_informales_preservados']} | Nulo válido de negocio preservado (no imputado) |",
            f"| Construcciones nuevas (2026) | {limp['construcciones_nuevas_2026_marcadas']} | Marcadas en `es_construccion_nueva_2026` |",
            f"| Inmuebles sin visita técnica | {limp['inmuebles_sin_visita_tecnica_marcados']} | Marcados en `sin_visita_tecnica` |",
            "",
        ]
    )
    md_path.write_text("\n".join(md_lines), encoding="utf-8")

    print(f"  - Reporte : {json_path}")
    print(f"  - Resumen : {md_path}")


def save_outputs(
    tables: Dict[str, DataFrame], output_dir: Path, export_csv: bool = True
) -> None:
    """Exporta todas las tablas limpias en Parquet y opcionalmente en CSV UTF-8 (un archivo por tabla)."""
    parquet_root = output_dir / "parquet"
    csv_root = output_dir / "csv"
    if export_csv:
        csv_root.mkdir(parents=True, exist_ok=True)

    for name, df in tables.items():
        df.coalesce(1).write.mode("overwrite").parquet(str(parquet_root / name))
        if export_csv:
            tmp_dir = csv_root / f"_tmp_{name}"
            (
                df.coalesce(1)
                .write.mode("overwrite")
                .option("header", True)
                .option("encoding", "UTF-8")
                .csv(str(tmp_dir))
            )
            part_files = list(tmp_dir.glob("part-*.csv"))
            if not part_files:
                raise RuntimeError(f"No se generó el archivo CSV para la tabla '{name}'")
            final_csv = csv_root / f"{name}.csv"
            shutil.move(str(part_files[0]), str(final_csv))
            shutil.rmtree(tmp_dir)

    print(f"Datos limpios guardados en: {output_dir}")
    print(f"  - Parquet : {parquet_root}")
    if export_csv:
        print(f"  - CSV     : {csv_root}")


def parse_args() -> argparse.Namespace:
    parser = argparse.ArgumentParser(
        description="Limpia y valida los CSV del reto Territorio Previene con PySpark."
    )
    parser.add_argument(
        "--input-dir",
        type=Path,
        default=DEFAULT_INPUT_DIR,
        help=f"Carpeta con los CSV originales (por defecto: {DEFAULT_INPUT_DIR})",
    )
    parser.add_argument(
        "--output-dir",
        type=Path,
        default=DEFAULT_OUTPUT_DIR,
        help=f"Carpeta destino para los datos limpios (por defecto: {DEFAULT_OUTPUT_DIR})",
    )
    parser.add_argument(
        "--no-csv",
        action="store_true",
        help="Exportar únicamente Parquet (omitir exportación a CSV).",
    )
    return parser.parse_args()


def main() -> None:
    args = parse_args()
    spark = build_spark()
    try:
        inm_raw = read_raw_csv(spark, args.input_dir / "inmuebles.csv")
        hog_raw = read_raw_csv(spark, args.input_dir / "hogares.csv")
        evt_raw = read_raw_csv(spark, args.input_dir / "eventos_historicos.csv")
        est_raw = read_raw_csv(spark, args.input_dir / "estaciones_lluvia.csv")
        llu_raw = read_raw_csv(spark, args.input_dir / "lluvia_horaria_sep2026.csv")
        cos_raw = read_raw_csv(spark, args.input_dir / "costos_referencia.csv")

        inm_clean, metrics = clean_inmuebles(inm_raw)
        raw_counts = {
            "inmuebles": metrics["inmuebles_raw"],
            "hogares": hog_raw.count(),
            "eventos_historicos": evt_raw.count(),
            "estaciones_lluvia": est_raw.count(),
            "lluvia_horaria_sep2026": llu_raw.count(),
            "costos_referencia": cos_raw.count(),
        }
        tables = {
            "inmuebles": inm_clean,
            "hogares": clean_hogares(hog_raw),
            "eventos_historicos": clean_eventos(evt_raw),
            "estaciones_lluvia": clean_estaciones(est_raw),
            "lluvia_horaria_sep2026": clean_lluvia(llu_raw),
            "costos_referencia": clean_costos(cos_raw),
        }

        report = validate_datasets(tables, raw_counts, metrics)
        save_outputs(tables, args.output_dir, export_csv=not args.no_csv)
        save_quality_report(report, args.output_dir)
    finally:
        spark.stop()


if __name__ == "__main__":
    main()
