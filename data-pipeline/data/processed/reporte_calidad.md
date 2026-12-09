# Reporte de Calidad de Datos — Antes vs. Después (PySpark ETL)

- **Generado (UTC):** `2026-12-09T20:33:56Z`
- **Estado de validaciones:** Todas aprobadas

## Conteo por tabla (antes vs. después)

| Tabla | Filas antes | Filas después | Duplicados eliminados |
| --- | ---: | ---: | ---: |
| `inmuebles` | 915 | 910 | 5 |
| `hogares` | 1220 | 1220 | 0 |
| `eventos_historicos` | 140 | 140 | 0 |
| `estaciones_lluvia` | 4 | 4 | 0 |
| `lluvia_horaria_sep2026` | 2880 | 2880 | 0 |
| `costos_referencia` | 8 | 8 | 0 |

## Correcciones y trazabilidad aplicada en `inmuebles`

| Regla aplicada | Registros | Detalle / Incertidumbre preservada |
| --- | ---: | --- |
| Duplicados eliminados por `id_inmueble` | 5 | Se conservó 1 registro único por inmueble |
| Coordenadas invertidas corregidas | 3 | Intercambio lat/lon marcado en `coord_corregida` |
| Barrios en MAYÚSCULAS normalizados | 6 | Forma canónica marcada en `barrio_normalizado` |
| `estado_estructural` faltante | 22 | Imputado como `"Sin dato"` + bandera `estado_estructural_faltante` |
| `material_predominante` faltante | 15 | Imputado como `"Sin dato"` + bandera `material_predominante_faltante` |
| Predios informales sin código predial | 380 | Nulo válido de negocio preservado (no imputado) |
| Construcciones nuevas (2026) | 41 | Marcadas en `es_construccion_nueva_2026` |
| Inmuebles sin visita técnica | 290 | Marcados en `sin_visita_tecnica` |
