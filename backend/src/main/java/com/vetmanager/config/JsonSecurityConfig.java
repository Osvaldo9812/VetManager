package com.vetmanager.config;

import java.util.List;
import com.fasterxml.jackson.core.StreamReadConstraints;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/** Apply input limits to HTTP only: trusted bundled SAT catalogs use the ordinary mapper. */
@Configuration(proxyBeanMethods=false)
class JsonSecurityConfig {
 @Bean WebMvcConfigurer constrainedHttpJson(ObjectMapper mapper){
  return new WebMvcConfigurer(){
   @Override public void extendMessageConverters(List<HttpMessageConverter<?>> converters){
    ObjectMapper limited=mapper.copy();
    limited.getFactory().setStreamReadConstraints(StreamReadConstraints.builder()
     .maxNestingDepth(100).maxStringLength(1_048_576).maxNumberLength(128).maxDocumentLength(3_145_728).build());
    for(var converter:converters)if(converter instanceof MappingJackson2HttpMessageConverter jackson)jackson.setObjectMapper(limited);
   }
  };
 }
}
