import java.net.URI;
import java.net.http.*;
import java.time.Duration;
public class Healthcheck {
 public static void main(String[] args){
  try{var client=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
   var request=HttpRequest.newBuilder(URI.create("http://127.0.0.1:8080/api/v1/health/readiness")).timeout(Duration.ofSeconds(4)).GET().build();
   var response=client.send(request,HttpResponse.BodyHandlers.ofString());
   System.exit(response.statusCode()==200 && response.body().contains("UP")?0:1);
  }catch(Exception ignored){System.exit(1);}
 }
}
