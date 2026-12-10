package com.vetmanager.common.web;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;
import static org.mockito.Mockito.*;import static org.assertj.core.api.Assertions.*;
class ReadinessControllerTest {
 @Test void returnsOnlyAvailabilityWhenDatabaseFails(){var db=mock(JdbcClient.class);when(db.sql("SELECT 1")).thenThrow(new IllegalStateException("private database detail"));var result=new ReadinessController(db).ready();assertThat(result.getStatusCode().value()).isEqualTo(503);assertThat(result.getBody().status()).isEqualTo("DOWN");assertThat(result.getHeaders().getCacheControl()).isEqualTo("no-store");}
 @Test void requiresASuccessfulDatabaseQuery(){var db=mock(JdbcClient.class,RETURNS_DEEP_STUBS);when(db.sql("SELECT 1").query(Integer.class).single()).thenReturn(1);assertThat(new ReadinessController(db).ready().getStatusCode().value()).isEqualTo(200);}
}
