package com.vetmanager.billing;
import com.vetmanager.billing.pac.*;
import org.springframework.beans.factory.annotation.Value;import org.springframework.context.annotation.*;import org.springframework.scheduling.annotation.EnableScheduling;
@Configuration @Profile("mysql") @EnableScheduling
class FiscalConfiguration{
 @Bean PacAdapter pacAdapter(@Value("${vet.fiscal.provider:LOCAL_TEST}")String provider){
  return switch(provider){case "LOCAL_TEST"->new LocalTestPac();case "PRODUCTION_DISABLED"->new ProductionPacUnavailable();default->throw new IllegalArgumentException("Proveedor fiscal no implementado: utiliza LOCAL_TEST o PRODUCTION_DISABLED.");};
 }
}
