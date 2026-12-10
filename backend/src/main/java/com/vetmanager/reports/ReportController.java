package com.vetmanager.reports;
import java.time.LocalDate;import com.vetmanager.security.AuthService.Identity;import com.vetmanager.branches.BranchError;
import com.vetmanager.common.web.ApiProblems;import jakarta.servlet.http.HttpServletRequest;
import org.springframework.context.annotation.Profile;import org.springframework.http.*;import org.springframework.security.core.annotation.AuthenticationPrincipal;import org.springframework.web.bind.annotation.*;import org.springframework.jdbc.core.simple.JdbcClient;import com.fasterxml.jackson.databind.ObjectMapper;
@RestController @Profile("mysql") @RequestMapping("/api/v1/reports")
class ReportController {
 private final ExpenseService expenses;private final ReportService service;private final JdbcClient db;private final ObjectMapper json;
 ReportController(ReportService service,JdbcClient db,ObjectMapper json,ExpenseService expenses){this.expenses=expenses;this.service=service;this.db=db;this.json=json;}
 @PostMapping("/expenses") ResponseEntity<?> expense(@AuthenticationPrincipal Identity actor,@jakarta.validation.Valid @RequestBody ExpenseService.Input input){return ResponseEntity.ok().body(java.util.Map.of("id",Long.toString(expenses.create(Long.parseLong(actor.id()),input))));}
 @PostMapping("/expenses/{id}/reverse") ResponseEntity<?> reverse(@AuthenticationPrincipal Identity actor,@PathVariable long id,@jakarta.validation.Valid @RequestBody ExpenseService.Reverse input){return ResponseEntity.ok().body(java.util.Map.of("id",Long.toString(expenses.reverse(Long.parseLong(actor.id()),id,input))));}
 @GetMapping("/context") ResponseEntity<?> context(@AuthenticationPrincipal Identity actor){return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.context(actor));}
 @GetMapping({"/{type}","/{type}/{format}"}) ResponseEntity<?> read(@AuthenticationPrincipal Identity actor,@PathVariable ReportType type,@PathVariable(required=false)String format,@RequestParam LocalDate from,@RequestParam LocalDate to,@RequestParam(defaultValue="-1")long branchId,@RequestParam(defaultValue="0")int page,@RequestParam(defaultValue="25")int size,@RequestParam(defaultValue="30")int expiryDays)throws com.fasterxml.jackson.core.JsonProcessingException {
  if(format!=null&&!format.equals("xlsx")&&!format.equals("pdf"))throw new BranchError(404,"Formato desconocido.");
  var report=service.read(actor,type,from,to,branchId,page,size,expiryDays,format!=null);
  if(format==null)return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(report);
  byte[] bytes=format.equals("xlsx")?ReportExport.xlsx(report):ReportExport.pdf(report);
  db.sql("INSERT INTO reporte_exportacion(creado_por,tipo,filtros,formato,filas) VALUES (?,?,?,?,?)").params(Long.parseLong(actor.id()),type.name(),json.writeValueAsString(java.util.Map.of("from",from.toString(),"to",to.toString(),"branches",report.branches().stream().map(b->b.id()).toList(),"expiryDays",expiryDays)),format,report.total()).update();
  return ResponseEntity.ok().cacheControl(CacheControl.noStore()).header("Content-Disposition","attachment; filename=vetmanager-"+type.name().toLowerCase()+"."+format).contentType(MediaType.parseMediaType(format.equals("pdf")?"application/pdf":"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")).body(bytes);
 }
 @ExceptionHandler(BranchError.class) ResponseEntity<ProblemDetail> error(BranchError e,HttpServletRequest request){var s=HttpStatus.valueOf(e.status);return ResponseEntity.status(s).contentType(MediaType.APPLICATION_PROBLEM_JSON).body(ApiProblems.create(s,"REPORTE",e.getMessage(),request));}
}
