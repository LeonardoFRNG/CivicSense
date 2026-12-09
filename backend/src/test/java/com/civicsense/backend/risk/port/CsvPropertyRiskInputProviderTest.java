package com.civicsense.backend.risk.port;

import com.civicsense.backend.risk.domain.HazardType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class CsvPropertyRiskInputProviderTest {
    @TempDir
    Path directorio;

    @Test
    void cargaLosCsvYAgregaLosHogaresPorInmueble() throws Exception {
        Files.writeString(directorio.resolve("inmuebles.csv"), """
                id_inmueble,id_zona,localidad,barrio,tipo_amenaza,nivel_amenaza,distancia_cauce_m,pendiente_terreno_pct,material_predominante,estado_estructural,tipo_ocupacion,eventos_previos,es_construccion_nueva_2026
                INM-1,ZI-01,Localidad Centro,"Barrio, Norte",inundacion,alta,25,,Bloque/concreto,Bueno,Formal,2,false
                INM-2,ZD-01,Localidad Centro,Barrio Sur,deslizamiento,media,,50,Bahareque,Malo,Informal,1,true
                INM-3,ZF-01,Localidad Centro,Centro,incendio_forestal,baja,,,Sin dato,Sin dato,Formal,0,false
                INM-4,ZF-02,Localidad Centro,Centro,incendio_forestal,baja,,,Mixto,Regular,Formal,0,false
                INM-5,ZI-02,Localidad Norte,Barrio Norte,inundacion,alta,20,,Materiales recuperados,Malo,Informal,2,true
                INM-6,ZI-02,Localidad Norte,Barrio Norte,inundacion,alta,10,,Madera,Regular,Formal,2,false
                """);
        Files.writeString(directorio.resolve("hogares.csv"), """
                id_hogar,id_inmueble,num_personas,menores_5,adultos_mayores,personas_discapacidad,grupo_sisben
                H-1,INM-1,3,1,0,0,B4
                H-2,INM-1,4,1,1,1,A1
                H-3,INM-1,2,0,1,0,Sin encuesta
                H-4,INM-2,2,0,1,0,D1
                H-5,INM-2,1,0,0,1,C5
                """);

        var proveedor = new CsvPropertyRiskInputProvider(directorio);
        var inundacion = proveedor.findById(" inm-1 ").orElseThrow();
        assertThat(inundacion.idZona()).isEqualTo("ZI-01");
        assertThat(inundacion.zona()).isEqualTo("Localidad Centro");
        assertThat(inundacion.barrio()).isEqualTo("Barrio, Norte");
        assertThat(inundacion.tipoAmenaza()).isEqualTo(HazardType.INUNDACION);
        assertThat(inundacion.nivelAmenaza()).isEqualTo("alta");
        assertThat(inundacion.distanciaCauceMetros()).isEqualTo(25.0);
        assertThat(inundacion.pendienteGrados()).isNull();
        assertThat(inundacion.material()).isEqualTo("SOLIDO");
        assertThat(inundacion.estadoEstructural()).isEqualTo("BUENO");
        assertThat(inundacion.ocupacionInformal()).isFalse();
        assertThat(inundacion.construccionNueva()).isFalse();
        assertThat(inundacion.eventosPrevios()).isEqualTo(2);
        assertThat(inundacion.grupoSisben()).isEqualTo("A");
        assertThat(inundacion.totalPersonas()).isEqualTo(9);
        assertThat(inundacion.personasExpuestas()).isEqualTo(9);
        assertThat(inundacion.menoresDeCinco()).isEqualTo(2);
        assertThat(inundacion.adultosMayores()).isEqualTo(2);
        assertThat(inundacion.personasConDiscapacidad()).isEqualTo(1);

        var deslizamiento = proveedor.findById("INM-2").orElseThrow();
        assertThat(deslizamiento.tipoAmenaza()).isEqualTo(HazardType.DESLIZAMIENTO);
        assertThat(deslizamiento.pendienteGrados()).isCloseTo(26.565051, within(0.000001));
        assertThat(deslizamiento.ocupacionInformal()).isTrue();
        assertThat(deslizamiento.construccionNueva()).isTrue();
        assertThat(deslizamiento.material()).isEqualTo("PRECARIO");
        assertThat(deslizamiento.grupoSisben()).isEqualTo("C");

        var incendio = proveedor.findById("INM-3").orElseThrow();
        assertThat(incendio.tipoAmenaza()).isEqualTo(HazardType.INCENDIO);
        assertThat(incendio.totalPersonas()).isZero();
        assertThat(incendio.grupoSisben()).isNull();
        assertThat(incendio.material()).isNull();
        assertThat(incendio.estadoEstructural()).isNull();
        assertThat(proveedor.findById("INM-4").orElseThrow().material()).isEqualTo("MIXTO");
        assertThat(proveedor.findById("INM-5").orElseThrow().material()).isEqualTo("PRECARIO");
        assertThat(proveedor.findById("INM-6").orElseThrow().material()).isEqualTo("PRECARIO");
        assertThat(proveedor.findAll(new PropertyRiskQuery("zi-01", "Barrio, Norte", HazardType.INUNDACION)))
                .containsExactly(inundacion);
    }
}
