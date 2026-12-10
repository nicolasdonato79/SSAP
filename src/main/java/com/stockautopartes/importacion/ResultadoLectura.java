package com.stockautopartes.importacion;

import java.util.List;
import java.util.Set;

/**
 * Lo que se leyó de un Excel. {@code codigosConError}: códigos (normalizados) de las filas que no se pudieron
 * cargar; si ese repuesto ya estaba publicado, queda como estaba (no se borra por un error en la fila).
 */
public record ResultadoLectura(List<FilaStock> filasOk, List<String> errores, Set<String> codigosConError) {

    public ResultadoLectura(List<FilaStock> filasOk, List<String> errores) {
        this(filasOk, errores, Set.of());
    }
}
