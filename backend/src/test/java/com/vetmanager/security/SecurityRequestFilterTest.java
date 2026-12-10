package com.vetmanager.security;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.ServletException;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.*;
import org.springframework.boot.test.system.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;
@org.junit.jupiter.api.extension.ExtendWith(OutputCaptureExtension.class)
class SecurityRequestFilterTest {
 @Test void minimizesEventFieldsAndDoesNotPersistQueryOrHeaders()throws Exception{var store=mock(SecurityAuditStore.class);var filter=new SecurityRequestFilter(store,new RequestRateLimiter(10,10),new ObjectMapper());var req=new MockHttpServletRequest("GET","/api/v1/medical-records/42/attachments/81");req.setRemoteAddr("127.0.0.1");req.setQueryString("token=private-query");req.addHeader("X-Forwarded-For","1.2.3.4");filter.doFilter(req,new MockHttpServletResponse(),(r,s)->{});verify(store).append(null,"GET","medical-records",42L,200,"127.0.0.1",null);}
 @Test void auditOutageDoesNotLogSqlOrRevertACommittedResponse(CapturedOutput output)throws Exception{var store=mock(SecurityAuditStore.class);doThrow(new IllegalStateException("PRIVATE-SQL-TOKEN")).when(store).append(any(),anyString(),anyString(),any(),anyInt(),any(),any());var filter=new SecurityRequestFilter(store,new RequestRateLimiter(10,10),new ObjectMapper());var response=new MockHttpServletResponse();filter.doFilter(new MockHttpServletRequest("POST","/api/v1/owners"),response,(r,s)->((jakarta.servlet.http.HttpServletResponse)s).setStatus(201));assertThat(response.getStatus()).isEqualTo(201);assertThat(output.getAll()).contains("SECURITY_AUDIT_WRITE_FAILED").doesNotContain("PRIVATE-SQL-TOKEN");}
 @Test void unexpectedFailureHasSanitizedModuleAndStatus(){var store=mock(SecurityAuditStore.class);var filter=new SecurityRequestFilter(store,new RequestRateLimiter(10,10),new ObjectMapper());var req=new MockHttpServletRequest("TRACE","/api/v1/private-name/42");req.setRemoteAddr("invalid\naddress");assertThatThrownBy(()->filter.doFilter(req,new MockHttpServletResponse(),(r,s)->{throw new ServletException("private error");})).isInstanceOf(ServletException.class);verify(store).append(null,"OTHER","other",null,500,null,null);}
}
