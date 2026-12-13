package com.panclick;

import java.sql.*;
import java.util.*;
import java.security.*;
import java.nio.charset.StandardCharsets;
// Informe reproducible de solo lectura para comparar dos estados de la restauración.
// Las filas se resumen localmente sin imprimir sus valores.
class AuditoriaComercio {
    public static void main(String[] args) throws Exception {
        String url = System.getenv("SPRING_DATASOURCE_URL");
        String u = System.getenv("SPRING_DATASOURCE_USERNAME");
        String s = System.getenv("SPRING_DATASOURCE_PASSWORD");
        if (!"jdbc:mysql://localhost:3306/panclick_pruebas_restauracion".equals(url)
                || !"validate".equals(System.getenv("SPRING_JPA_HIBERNATE_DDL_AUTO"))
                || !"pruebas".equals(System.getenv("SPRING_PROFILES_ACTIVE"))
                || u == null || s == null || s.isBlank() || u.isBlank())
            throw new IllegalStateException("Revise las variables de la restauración");
        try (var c = DriverManager.getConnection(url, u, s);
             var st = c.createStatement()) {
            try (var rs = st.executeQuery("SELECT DATABASE(), VERSION()")) {
                if (!rs.next() || !"panclick_pruebas_restauracion".equals(rs.getString(1))) throw new IllegalStateException();
                System.out.println("Esquema=" + rs.getString(1) + " MySQL=" + rs.getString(2));
            }
            c.setTransactionIsolation(Connection.TRANSACTION_REPEATABLE_READ);
            c.setReadOnly(true);
            c.setAutoCommit(false);
            for (String q : List.of(
                "SELECT COUNT(*) AS tablas FROM information_schema.tables WHERE table_schema=DATABASE() AND table_type='BASE TABLE'",
                "SELECT COUNT(*) AS triggers_existentes FROM information_schema.triggers WHERE trigger_schema=DATABASE()",
                "SELECT SUM(cantidad_disponible) AS unidades FROM productos",
                "SELECT COUNT(*) AS categorias_ficticias FROM categorias WHERE nombre LIKE 'E0709-%'",
                "SELECT COUNT(*) AS usuarios_ficticios FROM usuarios WHERE correo LIKE '%@example.invalid'",
                "SELECT constraint_type, COUNT(*) FROM information_schema.table_constraints WHERE table_schema=DATABASE() GROUP BY constraint_type",
                "SELECT COUNT(*) FROM information_schema.columns WHERE table_schema=DATABASE()",
                "SELECT COUNT(DISTINCT table_name,index_name) FROM information_schema.statistics WHERE table_schema=DATABASE()",
                "SELECT @@max_allowed_packet")) {
                System.out.println(q);
                try (var rs=st.executeQuery(q)) {
                    while(rs.next()) { for(int i=1;i<=rs.getMetaData().getColumnCount();i++) System.out.print(rs.getString(i)+" "); System.out.println(); }
                }
            }
            // SHOW CREATE TABLE no incluye los triggers. Compara también su definición y orden
            // sin publicar el cuerpo SQL ni el identificador del definidor.
            try (var rs = st.executeQuery("""
                    SELECT trigger_name,event_object_table,action_timing,event_manipulation,
                           action_order,action_statement,sql_mode,definer,character_set_client,
                           collation_connection,database_collation
                    FROM information_schema.triggers WHERE trigger_schema=DATABASE() ORDER BY trigger_name
                    """)) {
                while (rs.next()) {
                    var definicion = MessageDigest.getInstance("SHA-256");
                    for (int i = 1; i <= rs.getMetaData().getColumnCount(); i++) {
                        byte[] campo = rs.getBytes(i);
                        definicion.update(java.nio.ByteBuffer.allocate(4).putInt(campo.length).array());
                        definicion.update(campo);
                    }
                    System.out.println("Trigger " + rs.getString(1) + " " + HexFormat.of().formatHex(definicion.digest()));
                }
            }
            var tables = new ArrayList<String>();
            try (var rs = st.executeQuery("SELECT table_name FROM information_schema.tables WHERE table_schema=DATABASE() AND table_type='BASE TABLE' ORDER BY table_name")) {
                while(rs.next()) tables.add(rs.getString(1));
            }
            // El orden físico de filas y el contador autoincremental no intervienen en la huella.
            for (String t : tables) {
                var dig=MessageDigest.getInstance("SHA-256");
                var hashes=new ArrayList<String>();
                try (var rs=st.executeQuery("SELECT * FROM "+ident(t))) {
                    while(rs.next()) {
                        for (int i=1;i<=rs.getMetaData().getColumnCount();i++) {
                            byte[] bytes=rs.getBytes(i);
                            dig.update(java.nio.ByteBuffer.allocate(4).putInt(bytes==null?-1:bytes.length).array());
                            if(bytes!=null) dig.update(bytes);
                        }
                        hashes.add(HexFormat.of().formatHex(dig.digest()));
                    }
                }
                hashes.sort(null);
                try(var rs=st.executeQuery("SHOW CREATE TABLE "+ident(t))) {
                    rs.next();
                    dig.update(rs.getString(2).replaceAll(" AUTO_INCREMENT=[0-9]+","").getBytes(StandardCharsets.UTF_8));
                }
                for(String hash:hashes) dig.update(hash.getBytes(StandardCharsets.US_ASCII));
                System.out.println(t+" "+hashes.size()+" "+HexFormat.of().formatHex(dig.digest()));
            }
            // Valida también las claves foráneas compuestas sin mostrar identificadores de registros.
            var fks=new TreeMap<String,List<String[]>>();
            try(var rs=st.executeQuery("SELECT table_name,constraint_name,column_name,referenced_table_name,referenced_column_name FROM information_schema.key_column_usage WHERE table_schema=DATABASE() AND referenced_table_schema=DATABASE() ORDER BY ordinal_position")) {
                while(rs.next()) fks.computeIfAbsent(rs.getString(1)+"/"+rs.getString(2),key->new ArrayList<>()).add(new String[]{rs.getString(1),rs.getString(3),rs.getString(4),rs.getString(5)});
            }
            long h=0;
            for(var fk:fks.values()) {
                var join=new StringJoiner(" AND ");
                var nn=new StringJoiner(" AND ");
                for(var k:fk) {join.add("p."+ident(k[3])+"=h."+ident(k[1]));nn.add("h."+ident(k[1])+" IS NOT NULL");}
                var k=fk.getFirst();
                try(var rs=st.executeQuery("SELECT COUNT(*) FROM "+ident(k[0])+" h WHERE "+nn+" AND NOT EXISTS (SELECT 1 FROM "+ident(k[2])+" p WHERE "+join+")")) {rs.next(); h+=rs.getLong(1);}
            }
            System.out.println("FK verificadas="+fks.size()+" filas huerfanas="+h);
            c.rollback();
        } catch(SQLException e) {System.err.println("SQLState="+e.getSQLState()+" codigo="+e.getErrorCode());System.exit(2);}
    }
    static String ident(String s) {return "`"+s.replace("`","``")+"`";}
}
