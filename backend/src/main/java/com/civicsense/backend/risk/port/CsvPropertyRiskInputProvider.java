package com.civicsense.backend.risk.port;

import com.civicsense.backend.risk.domain.HazardType;
import com.civicsense.backend.risk.domain.PropertyRiskInput;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;
import tools.jackson.core.type.TypeReference;
import tools.jackson.dataformat.csv.CsvMapper;
import tools.jackson.dataformat.csv.CsvSchema;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;

/** Lee una instantánea del sample limpio al arrancar el backend. */
@Repository
@Profile("!risk-fixtures")
public class CsvPropertyRiskInputProvider implements PropertyRiskInputProvider {
    private static final Path DIRECTORIO_SAMPLE = Path.of("data-pipeline", "data", "processed", "csv");
    private static final TypeReference<Map<String, String>> FILA = new TypeReference<>() {};

    private final Map<String, PropertyRiskInput> porId;
    private final List<PropertyRiskInput> inmuebles;

    @Autowired
    public CsvPropertyRiskInputProvider(@Value("${civicsense.risk.csv.directorio:}") String directorio) {
        this(directorio.isBlank() ? directorioDelSample() : Path.of(directorio));
    }

    CsvPropertyRiskInputProvider(Path directorio) {
        var mapper = CsvMapper.builder().build();
        var hogares = new HashMap<String, Demografia>();
        var idsHogar = new HashSet<String>();
        leer(mapper, directorio.resolve("hogares.csv"), fila -> {
            if (!idsHogar.add(id(fila, "id_hogar"))) {
                throw new IllegalArgumentException("ID de hogar duplicado");
            }
            hogares.merge(id(fila, "id_inmueble"), new Demografia(
                    conteo(fila, "num_personas"), conteo(fila, "menores_5"), conteo(fila, "adultos_mayores"),
                    conteo(fila, "personas_discapacidad"), sisben(campo(fila, "grupo_sisben"))), Demografia::sumar);
        });
        var cargados = new LinkedHashMap<String, PropertyRiskInput>();
        var amenazasPorZona = new HashMap<String, HazardType>();
        leer(mapper, directorio.resolve("inmuebles.csv"), fila -> {
            String id = id(fila, "id_inmueble");
            var demografia = hogares.getOrDefault(id, Demografia.SIN_HOGARES);
            var inmueble = new PropertyRiskInput(id, campo(fila, "localidad"), campo(fila, "barrio"),
                    amenaza(campo(fila, "tipo_amenaza")), campo(fila, "nivel_amenaza"),
                    decimal(fila, "distancia_cauce_m"), grados(decimal(fila, "pendiente_terreno_pct")),
                    material(campo(fila, "material_predominante")), estado(campo(fila, "estado_estructural")),
                    informal(campo(fila, "tipo_ocupacion")), demografia.menores(), demografia.mayores(),
                    demografia.discapacidad(), demografia.personas(), demografia.sisben(), demografia.personas(),
                    conteo(fila, "eventos_previos"), id(fila, "id_zona"),
                    Boolean.parseBoolean(campo(fila, "es_construccion_nueva_2026")));
            if (cargados.putIfAbsent(id, inmueble) != null) {
                throw new IllegalArgumentException("ID de inmueble duplicado");
            }
            var amenazaZona = amenazasPorZona.putIfAbsent(inmueble.idZona(), inmueble.tipoAmenaza());
            if (amenazaZona != null && amenazaZona != inmueble.tipoAmenaza()) {
                throw new IllegalArgumentException("Una zona del sample tiene más de un tipo de amenaza");
            }
        });
        if (cargados.isEmpty() || !cargados.keySet().containsAll(hogares.keySet())) {
            throw new IllegalStateException("El sample debe contener inmuebles y cada hogar debe referir a uno");
        }
        porId = Map.copyOf(cargados);
        inmuebles = List.copyOf(cargados.values());
    }

    @Override
    public Optional<PropertyRiskInput> findById(String idInmueble) {
        return idInmueble == null ? Optional.empty()
                : Optional.ofNullable(porId.get(idInmueble.strip().toUpperCase(Locale.ROOT)));
    }

    @Override
    public List<PropertyRiskInput> findAll(PropertyRiskQuery query) {
        return query == null ? inmuebles : inmuebles.stream().filter(query::coincide).toList();
    }

    private static Path directorioDelSample() {
        Path cwd = Path.of("").toAbsolutePath();
        for (Path ruta = cwd; ruta != null; ruta = ruta.getParent()) {
            Path sample = ruta.resolve(DIRECTORIO_SAMPLE);
            if (Files.isDirectory(sample)) {
                return sample;
            }
        }
        throw new IllegalStateException("Configura civicsense.risk.csv.directorio con la ruta del sample limpio");
    }

    private static void leer(CsvMapper mapper, Path archivo, Consumer<Map<String, String>> procesar) {
        int fila = 1;
        try (var entrada = Files.newBufferedReader(archivo);
             var registros = mapper.readerFor(FILA).with(CsvSchema.emptySchema().withHeader())
                     .<Map<String, String>>readValues(entrada)) {
            while (registros.hasNextValue()) {
                fila++;
                procesar.accept(registros.nextValue());
            }
        } catch (IOException | RuntimeException ex) {
            throw new IllegalStateException("No se pudo cargar " + archivo + " cerca de la fila " + fila, ex);
        }
    }

    private static String campo(Map<String, String> fila, String columna) {
        if (!fila.containsKey(columna)) {
            throw new IllegalArgumentException("Falta la columna " + columna);
        }
        String valor = fila.get(columna);
        return valor == null ? "" : valor.strip();
    }

    private static String id(Map<String, String> fila, String columna) {
        String valor = campo(fila, columna);
        if (valor.isEmpty()) {
            throw new IllegalArgumentException("ID vacío en " + columna);
        }
        return valor.toUpperCase(Locale.ROOT);
    }

    private static int conteo(Map<String, String> fila, String columna) {
        int valor = Integer.parseInt(campo(fila, columna));
        if (valor < 0) {
            throw new IllegalArgumentException("Conteo negativo en " + columna);
        }
        return valor;
    }

    private static Double decimal(Map<String, String> fila, String columna) {
        String valor = campo(fila, columna);
        return valor.isEmpty() ? null : Double.valueOf(valor);
    }

    private static Double grados(Double porcentaje) {
        return porcentaje == null || !Double.isFinite(porcentaje) || porcentaje < 0
                ? null : Math.toDegrees(Math.atan(porcentaje / 100.0));
    }

    private static HazardType amenaza(String valor) {
        return switch (valor.toLowerCase(Locale.ROOT)) {
            case "inundacion" -> HazardType.INUNDACION;
            case "deslizamiento" -> HazardType.DESLIZAMIENTO;
            case "incendio_forestal", "incendio" -> HazardType.INCENDIO;
            default -> throw new IllegalArgumentException("Tipo de amenaza fuera del esquema del sample");
        };
    }

    private static Boolean informal(String valor) {
        return switch (valor.toLowerCase(Locale.ROOT)) {
            case "formal" -> false;
            case "informal" -> true;
            default -> null;
        };
    }

    private static String material(String valor) {
        return switch (valor.toLowerCase(Locale.ROOT)) {
            case "bloque/concreto" -> "SOLIDO";
            case "mixto" -> "MIXTO";
            case "madera", "materiales recuperados", "bahareque" -> "PRECARIO";
            default -> null;
        };
    }

    private static String estado(String valor) {
        return valor.isEmpty() || valor.equalsIgnoreCase("Sin dato") ? null : valor.toUpperCase(Locale.ROOT);
    }

    private static String sisben(String valor) {
        String grupo = valor.toUpperCase(Locale.ROOT);
        return grupo.matches("[A-D][0-9]*") ? grupo.substring(0, 1) : null;
    }

    private record Demografia(int personas, int menores, int mayores, int discapacidad, String sisben) {
        private static final Demografia SIN_HOGARES = new Demografia(0, 0, 0, 0, null);

        private Demografia sumar(Demografia otro) {
            String grupo = sisben;
            if (grupo == null || (otro.sisben != null && otro.sisben.compareTo(grupo) < 0)) {
                grupo = otro.sisben;
            }
            return new Demografia(Math.addExact(personas, otro.personas), Math.addExact(menores, otro.menores),
                    Math.addExact(mayores, otro.mayores), Math.addExact(discapacidad, otro.discapacidad), grupo);
        }
    }
}
