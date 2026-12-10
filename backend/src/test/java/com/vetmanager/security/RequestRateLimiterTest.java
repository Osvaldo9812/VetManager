package com.vetmanager.security;
import java.time.Duration;import java.util.concurrent.*;import java.util.concurrent.atomic.*;
import org.junit.jupiter.api.Test;import static org.assertj.core.api.Assertions.*;
class RequestRateLimiterTest {
 @Test void budgetsAreIndependentAndExpireWithoutSleeping(){var now=new AtomicLong();var rate=new RequestRateLimiter(3,2,10,now::get);assertThat(rate.allow("127.0.0.1",true)).isTrue();assertThat(rate.allow("127.0.0.1",true)).isTrue();assertThat(rate.allow("127.0.0.1",true)).isFalse();assertThat(rate.allow("127.0.0.1",false)).isTrue();now.set(Duration.ofMinutes(1).toNanos());assertThat(rate.allow("127.0.0.1",true)).isTrue();}
 @Test void exhaustedCapacityDoesNotEvictExistingBudgets(){var rate=new RequestRateLimiter(2,2,1,()->0L);assertThat(rate.allow("a",false)).isTrue();assertThat(rate.allow("b",false)).isFalse();assertThat(rate.allow("a",false)).isTrue();assertThat(rate.allow("a",false)).isFalse();}
 @Test void concurrentAttemptsCannotExceedBudget()throws Exception{var rate=new RequestRateLimiter(10,10,10,()->0L);var accepted=new AtomicInteger();try(var pool=Executors.newFixedThreadPool(8)){var futures=new java.util.ArrayList<Future<?>>();for(int i=0;i<100;i++)futures.add(pool.submit(()->{if(rate.allow("same",true))accepted.incrementAndGet();}));for(var f:futures)f.get(5,TimeUnit.SECONDS);}assertThat(accepted).hasValue(10);}
 @Test void loginAliasesShareTheSameAccountLimit(){var rate=new LoginThrottle();for(int i=0;i<10;i++)assertThat(rate.allow("address-"+i,i%2==0?"ÁDMIN":" admin ")).isTrue();assertThat(rate.allow("another","ADMIN")).isFalse();}
}
