package com.vetmanager.owners;
import java.time.LocalDate;import org.junit.jupiter.api.Test;import org.springframework.jdbc.core.simple.JdbcClient;import static org.mockito.Mockito.*;import static org.assertj.core.api.Assertions.*;
class OwnerServiceTest{
 @Test void invertedDateRangeIsRejectedBeforeRepositoryAccess(){var repository=mock(OwnerRepository.class);var db=mock(JdbcClient.class);var service=new OwnerService(repository,db);assertThatThrownBy(()->service.list("",OwnerDtos.State.ACTIVE,LocalDate.of(2026,2,2),LocalDate.of(2026,2,1),0,20)).isInstanceOf(OwnerError.class);verifyNoInteractions(repository,db);}
 @Test void outOfMysqlDateRangeNeverQueriesTheDatabase(){var repository=mock(OwnerRepository.class);var db=mock(JdbcClient.class);var service=new OwnerService(repository,db);assertThatThrownBy(()->service.list("",OwnerDtos.State.ALL,LocalDate.of(999,1,1),null,0,20)).isInstanceOf(OwnerError.class);verifyNoInteractions(repository,db);}
}
