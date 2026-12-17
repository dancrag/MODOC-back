package com.modoc.domain.controller;

import org.hibernate.resource.jdbc.spi.StatementInspector;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * StatementInspector de pruebas: registra cada SQL que Hibernate envía a la base de datos para
 * comprobar que el paginado y el filtrado se resuelven en la consulta (y sin N+1 de partidas).
 * Se activa por propiedad solo en OrdenesPaginacionApiTest.
 */
public class SqlCapturadoInspector implements StatementInspector {

    static final List<String> SQL = new CopyOnWriteArrayList<>();

    @Override
    public String inspect(String sql) {
        SQL.add(sql);
        return sql;
    }
}
