# Especificación del Modelo Explicable de Riesgo — CivicSense (`KAN-14`)

Especificación matemática, ponderaciones, rangos, tratamiento de incertidumbre y contrato de explicabilidad del modelo de clasificación de riesgo (`0–100`) para el reto **Territorio Previene**.

> **Nota metodológica:** El modelo es **100 % determinístico y explicable** (no usa IA generativa en el cálculo). Está alineado con la **Ley 1523 de 2012**, donde el riesgo emerge de la interacción entre **Amenaza**, **Vulnerabilidad** (física y social) y **Exposición**.

---

## 1. Fórmula principal (`0–100`)

$$
R = \text{round}\!\left(100 \times \sqrt{A \cdot \big(0.50 \cdot V_f + 0.50 \cdot V_s\big)} \times E,\; 2\right)
$$

donde:
- $A \in [0, 1]$: índice de **Amenaza** del sitio y su historial zonal.
- $V_f \in [0, 1]$: índice de **Vulnerabilidad física** de la edificación.
- $V_s \in [0, 1]$: índice de **Vulnerabilidad social** de los hogares residentes.
- $V = 0.50 \cdot V_f + 0.50 \cdot V_s \in [0, 1]$: **Vulnerabilidad combinada** (equilibrio 50/50 entre fragilidad constructiva y social).
- $E \in [0, 1]$: factor de **Exposición** (personas y bienes expuestos en el inmueble).

### ¿Por qué esta formulación y no un producto simple?
1. **Física de gestión del riesgo preservada:** si $A = 0$ (sin amenaza), $V = 0$ (sin fragilidad) o $E = 0$ (inmueble reubicado), entonces **$R = 0$**.
2. **Sin compresión artificial de escala:** el producto lineal $100 \cdot A \cdot V \cdot E$ comprime tres valores en $[0,1]$ y dejaba el puntaje máximo del dataset en `73.35` (mediana `28.46`). La media geométrica $\sqrt{A \cdot V}$ preserva la interacción multiplicativa y despliega el puntaje en un rango interpretable **`16.36 – 85.64`** (mediana `48.90`).
3. **Simulación directa (`KAN-17`):** permite recalcular el efecto de cada medida de prevención de manera transparente (obras de mitigación reducen $A$, mejoramiento estructural reduce $V_f$, reubicación lleva $E \to 0$).

---

## 2. Definición de subíndices, variables y ponderaciones

### 2.1 Amenaza ($A \in [0, 1]$)

$$
A = 0.50 \cdot a_{\text{nivel}} + 0.30 \cdot a_{\text{sitio}} + 0.20 \cdot a_{\text{hist}}
$$

| Componente | Peso | Variable(s) fuente | Regla de puntuación (`0–1`) |
| --- | ---: | --- | --- |
| Nivel de amenaza del sitio ($a_{\text{nivel}}$) | **50 %** | `inmuebles.nivel_amenaza` | `alta = 1.00`, `media = 0.65`, `baja = 0.30` |
| Severidad física del sitio ($a_{\text{sitio}}$) | **30 %** | Condicional según `tipo_amenaza`: | |
| ↳ Inundación | | `distancia_cauce_m` | `≤ 30 m = 1.00` · `31–75 m = 0.75` · `76–150 m = 0.45` · `> 150 m = 0.20` |
| ↳ Deslizamiento | | `pendiente_terreno_pct` | `≥ 35 % = 1.00` · `25–34.9 % = 0.75` · `15–24.9 % = 0.45` · `< 15 % = 0.20` |
| ↳ Incendio forestal | | `distancia_vegetacion_m` | `≤ 50 m = 1.00` · `51–120 m = 0.70` · `121–180 m = 0.40` · `> 180 m = 0.20` |
| Recurrencia histórica zonal ($a_{\text{hist}}$) | **20 %** | `COUNT(eventos_historicos)` por `id_zona` | $\min\!\big(1.0,\; \text{eventos\_zona} / 15\big)$ *(rango real del sample: 5 a 15 eventos)* |

---

### 2.2 Vulnerabilidad física ($V_f \in [0, 1]$)

$$
V_f = 0.28 \cdot vf_{\text{estado}} + 0.24 \cdot vf_{\text{material}} + 0.16 \cdot vf_{\text{ocupacion}} + 0.16 \cdot vf_{\text{eventos}} + 0.16 \cdot vf_{\text{infra}}
$$

| Componente | Peso | Variable fuente | Regla de puntuación (`0–1`) |
| --- | ---: | --- | --- |
| Estado estructural ($vf_{\text{estado}}$) | **28 %** | `estado_estructural` | `Malo = 1.00` · `Sin dato = 0.65`* · `Regular = 0.55` · `Bueno = 0.15` |
| Material predominante ($vf_{\text{material}}$) | **24 %** | `material_predominante` | `Materiales recuperados = 1.00` · `Madera = 0.85` · `Bahareque = 0.75` · `Sin dato = 0.65`* · `Mixto = 0.50` · `Bloque/concreto = 0.20` |
| Tipo de ocupación ($vf_{\text{ocupacion}}$) | **16 %** | `tipo_ocupacion` | `Informal = 1.00` · `Formal = 0.25` |
| Historial de afectación del inmueble ($vf_{\text{eventos}}$) | **16 %** | `eventos_previos` | $\min\!\big(1.0,\; \text{eventos\_previos} / 4\big)$ *(0 → 0.00, 1 → 0.25, 2 → 0.50, 3 → 0.75, ≥4 → 1.00)* |
| Infraestructura de protección ($vf_{\text{infra}}$) | **16 %** | `tiene_muro_contencion`, `tiene_alcantarillado` | Si `deslizamiento`: $0.65 \cdot \text{sin\_muro} + 0.35 \cdot \text{sin\_alcant}$ (`muro: False=1.00, True=0.15`; `alcant: False=1.00, True=0.20`). En inundación/incendio: solo `alcant` (`False=1.00, True=0.20`). |

*\*Principio de precaución para faltantes (ver Sección 4).*

---

### 2.3 Vulnerabilidad social ($V_s \in [0, 1]$)

- Para los **23 inmuebles de uso `Comercial` sin hogares residentes (`num_hogares = 0`)**: se asigna $V_s = 0.20$ (base sin población residente vulnerable).
- Para inmuebles con **uno o más hogares (`num_hogares ≥ 1`)**:

$$
V_s = 0.40 \cdot vs_{\text{pob\_vuln}} + 0.35 \cdot vs_{\text{sisben}} + 0.15 \cdot vs_{\text{tenencia}} + 0.10 \cdot vs_{\text{brecha}}
$$

| Componente | Peso | Variable(s) fuente | Regla de puntuación (`0–1`) |
| --- | ---: | --- | --- |
| Población especialmente vulnerable ($vs_{\text{pob\_vuln}}$) | **40 %** | `personas_discapacidad`, `menores_5`, `adultos_mayores` | $\min\!\big(1.0,\; p_{\text{disc}} + p_{\text{men5}} + p_{\text{am}}\big)$ donde:<br>• `personas_discapacidad > 0` → `0.45` (evacuación asistida)<br>• `menores_5`: `1 → 0.22`, `≥ 2 → 0.35`<br>• `adultos_mayores`: `1 → 0.18`, `≥ 2 → 0.30` |
| Condición socioeconómica ($vs_{\text{sisben}}$) | **35 %** | `hogares.grupo_sisben` *(peor hogar del inmueble)* | `A = 1.00` · `B = 0.75` · `Sin encuesta = 0.65`* · `C = 0.45` · `D = 0.20` |
| Fragilidad de tenencia ($vs_{\text{tenencia}}$) | **15 %** | `hogares.tenencia` *(peor hogar del inmueble)* | `Posesión sin título = 1.00` · `Familiar/cedida = 0.70` · `Arriendo = 0.55` · `Propia = 0.25` |
| Brecha institucional y de alerta ($vs_{\text{brecha}}$) | **10 %** | `sin_visita_tecnica`, `hogares.acepta_notificaciones` | `0.60` si `sin_visita_tecnica = True` + `0.40` si **ningún** hogar del inmueble tiene `acepta_notificaciones = True` |

> **Regla de agregación multi-hogar:** cuando en un inmueble habitan 2 o 3 hogares, en `grupo_sisben` y `tenencia` se toma el **máximo valor de vulnerabilidad** (el hogar más frágil) para evitar diluir necesidades críticas al promediar.

---

### 2.4 Exposición ($E \in [0, 1]$)

| Condición del inmueble | Factor $E$ | Justificación |
| --- | ---: | --- |
| Reubicado *(solo en simulación `KAN-17`)* | **`0.00`** | Elimina la exposición en zona de amenaza ($R = 0$) |
| Uso `Comercial` sin residentes (`num_personas = 0`) | **`0.50`** | Exposición patrimonial y de ocupación diurna, menor que vivienda habitada |
| `1 – 2` personas | **`0.70`** | Baja densidad residencial |
| `3 – 4` personas | **`0.80`** | Hogar promedio |
| `5 – 6` personas | **`0.90`** | Alta densidad / hogar numeroso |
| `7 – 9` personas | **`0.96`** | Multi-hogar o hacinamiento |
| `≥ 10` personas | **`1.00`** | Máxima exposición humana |

---

## 3. Niveles de riesgo y calibración sobre el sample limpio (910 inmuebles)

| Nivel | Rango de puntaje ($R$) | Color sugerido (mapa) | Inmuebles | % | Personas | Menores <5 | Adultos mayores | Discapacidad | Acción orientadora |
| --- | :---: | :---: | ---: | ---: | ---: | ---: | ---: | ---: | --- |
| **`CRITICO`** | `65.00 – 100.00` | `#DC2626` (Rojo) | **97** | 10,7 % | **838** | 156 | 96 | 19 | Intervención inmediata (reubicación o mitigación prioritaria) |
| **`ALTO`** | `50.00 – 64.99` | `#EA580C` (Naranja) | **324** | 35,6 % | **1.878** | 374 | 166 | 33 | Mitigación estructural/hidráulica y control prioritario |
| **`MEDIO`** | `35.00 – 49.99` | `#EAB308` (Amarillo) | **379** | 41,6 % | **1.604** | 288 | 147 | 29 | Vigilancia, control de ocupación y comunicación preventiva |
| **`BAJO`** | `0.00 – 34.99` | `#16A34A` (Verde) | **110** | 12,1 % | **240** | 47 | 22 | 4 | Monitoreo rutinario y comunicación general |
| **Total** | | | **910** | **100 %** | **4.560** | **865** | **431** | **85** | |

### Comportamiento verificado en casos clave del reto
- **Top zonas por puntaje promedio:** `ZI-05` (`52.75`, 13 críticos), `ZI-07` (`51.91`, 7 críticos), `ZD-01` (`51.41`, 12 críticos), `ZI-01` (`51.25`, 17 críticos), `ZD-04` (`50.49`, 11 críticos), `ZI-04` (`50.36`, 8 críticos).
- **41 construcciones nuevas de 2026 (100 % informales):** `7 CRÍTICO`, `24 ALTO`, `6 MEDIO`, `4 BAJO` (75,6 % quedan en niveles prioritarios y llevan bandera `es_construccion_nueva_2026 = True` para control y visita técnica).
- **37 inmuebles con faltantes imputados (`"Sin dato"`):** `4 CRÍTICO`, `17 ALTO`, `14 MEDIO`, `2 BAJO` (0 valores nulos en el puntaje final).

### Casos de referencia verificados (vectores de prueba para `KAN-15`)

Estos 5 inmuebles verificados directamente desde `docs/modelo_riesgo_config.json` sirven como pruebas unitarias para confirmar que el motor de Spring Boot (`KAN-15`) coincide al centésimo con el modelo de datos:

| Caso | `id_inmueble` | Zona / Amenaza | $A$ | $V_f$ | $V_s$ | $E$ | Puntaje ($R$) | Nivel | `incertidumbre_datos` |
| --- | --- | --- | ---: | ---: | ---: | ---: | ---: | :---: | :---: |
| Top #1 más crítico | `INM-00483` | `ZD-01` deslizamiento (alta) | `0.933` | `0.679` | `0.893` | `1.00` | **`85.64`** | `CRITICO` | `False` |
| Construcción nueva 2026 | `INM-00443` | `ZI-07` inundación (alta) | `0.920` | `0.720` | `0.640` | `1.00` | **`79.09`** | `CRITICO` | `False` |
| Faltante (`Sin dato`) | `INM-00020` | `ZI-01` inundación (alta) | `0.872` | `0.614` | `0.712` | `0.96` | **`72.98`** | `CRITICO` | `True` |
| Uso Comercial (0 hogares) | `INM-00614` | `ZD-02` deslizamiento (alta) | `0.947` | `0.838` | `0.200` | `0.50` | **`35.05`** | `MEDIO` | `False` |
| Menor riesgo (Bajo) | `INM-00292` | `ZI-05` inundación (baja) | `0.410` | `0.322` | `0.200` | `0.50` | **`16.36`** | `BAJO` | `False` |

---

## 4. Tratamiento explícito de faltantes e incertidumbre

Para cumplir el principio de **no ocultar incertidumbre**:
1. `estado_estructural = "Sin dato"` (22 casos), `material_predominante = "Sin dato"` (15 casos) y `grupo_sisben = "Sin encuesta"` (43 hogares) reciben un puntaje conservador de **`0.65`** (principio de precaución: superior a `Regular`/`C`, inferior a `Malo`/`A`) para evitar subestimar un riesgo real por falta de levantamiento en campo.
2. El modelo expone el campo booleano **`incertidumbre_datos`** (`True` si `estado_estructural_faltante` o `material_predominante_faltante` o algún hogar tiene `Sin encuesta`) y recomienda visita técnica de verificación en la ficha del inmueble.
3. Los **nulos válidos de negocio** (`codigo_predial` y `avaluo_catastral_cop` en informales, `distancia_cauce_m` fuera de inundación, `tiene_muro_contencion` fuera de deslizamiento, etc.) **no penalizan como error**; cada dimensión usa únicamente las variables aplicables a su tipo de amenaza.

---

## 5. Contrato de explicabilidad para Backend (`KAN-15`) y Frontend (`KAN-20`)

La configuración numérica exacta vive en [`docs/modelo_riesgo_config.json`](./modelo_riesgo_config.json) para que **Spring Boot (`KAN-15`)** y **Python (`KAN-17`, `KAN-30`)** produzcan resultados idénticos al centésimo.

Al consultar un inmueble (`GET /api/inmuebles/{id}/riesgo`), el motor debe devolver:
- `puntaje` (`0–100`) y `nivel` (`CRITICO | ALTO | MEDIO | BAJO`)
- `posicion_ranking` (1 a 910, desempatando por `num_personas DESC`, `personas_discapacidad + menores_5 + adultos_mayores DESC`, `id_inmueble ASC`)
- `subindices`: `{ "amenaza": A, "vulnerabilidad_fisica": Vf, "vulnerabilidad_social": Vs, "exposicion": E }`
- `factores_principales`: lista ordenada descendente de los factores que más subieron el puntaje, cada uno con `{ "dimension", "variable", "valor_observado", "puntaje_factor", "peso_en_dimension", "descripcion" }`
- `alertas_calidad`: `{ "incertidumbre_datos": bool, "es_construccion_nueva_2026": bool, "sin_visita_tecnica": bool }`

---

## 6. Supuestos base para simulación de reducción (`KAN-17`)

Cada medida del plan de prevención modifica parámetros explícitos de la misma fórmula (no son predicciones validadas de ingeniería, sino **estimaciones transparentes para planeación**):

| Medida del plan | Parámetro(s) modificados al simular | Efecto esperado |
| --- | --- | --- |
| **Reubicación de vivienda** | $E \leftarrow 0.00$ | Riesgo baja a `0.00` (exposición eliminada) |
| **Obra de mitigación física** *(muro de contención en deslizamiento / control de inundación / franja cortafuego)* | $A \leftarrow A \times 0.65$ *(y en deslizamiento `tiene_muro_contencion = True`)* | Reduce la amenaza efectiva en la zona |
| **Mejoramiento estructural + saneamiento** | `estado_estructural` → `Bueno` (`0.15`), `material_predominante` → al menos `Mixto` (`≤ 0.50`), `tiene_alcantarillado = True` | Reduce drásticamente $V_f$ |
| **Vigilancia, visita técnica y comunicación** | `sin_visita_tecnica = False` y mejora de cobertura de alerta ($vs_{\text{brecha}} \leftarrow 0.00$) | Reduce $V_s$ y cierra brecha en construcciones nuevas 2026 |
