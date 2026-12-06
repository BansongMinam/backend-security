package com.acme.procure.operations;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.sql.Connection;
import java.sql.DatabaseMetaData;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;

class SupportControllerTest {
  @Test
  void bundleDoesNotExposeConnectionUrlOrServerPaths() throws Exception {
    DataSource source = mock(DataSource.class);
    Connection connection = mock(Connection.class);
    DatabaseMetaData metadata = mock(DatabaseMetaData.class);
    when(source.getConnection()).thenReturn(connection);
    when(connection.getMetaData()).thenReturn(metadata);
    when(metadata.getURL()).thenReturn("jdbc:postgresql://10.0.0.5:5432/procureflow");
    when(metadata.getDatabaseProductVersion()).thenReturn("17.0");
    when(metadata.getDriverVersion()).thenReturn("42.7");

    var bundle = new SupportController(source).bundle();

    assertEquals("procureflow", bundle.get("service"));
    assertEquals("17.0", bundle.get("databaseVersion"));
    assertFalse(bundle.containsKey("databaseUrl"));
    assertFalse(bundle.containsKey("workingDirectory"));
    assertFalse(bundle.values().contains(System.getProperty("user.dir")));
    assertFalse(bundle.toString().contains("10.0.0.5"));
  }
}
