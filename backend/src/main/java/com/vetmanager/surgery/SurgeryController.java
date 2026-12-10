package com.vetmanager.surgery;

import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import com.vetmanager.common.web.ApiProblems;
import com.vetmanager.security.AuthService.Identity;
import com.vetmanager.surgery.SurgeryDtos.*;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.context.annotation.Profile;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@Profile("mysql")
@RequestMapping("/api/v1/surgeries")
class SurgeryController {
    private final SurgeryService service;
    SurgeryController(SurgeryService service){this.service=service;}
    @GetMapping("/context")
    ResponseEntity<Context> context(@AuthenticationPrincipal Identity actor){return response(service.context(actor));}
    @GetMapping
    ResponseEntity<List<Summary>> history(@AuthenticationPrincipal Identity actor,@RequestParam(required=false) @Positive Long pet,
            @RequestParam(required=false) State state,@RequestParam(defaultValue="0") @Min(0) @Max(100000) int page){
        return response(service.history(actor,pet,state,page));
    }
    @GetMapping("/{id}")
    ResponseEntity<SurgicalProcedure> detail(@AuthenticationPrincipal Identity actor,@PathVariable @Positive long id){return response(service.detail(actor,id));}
    @PostMapping
    ResponseEntity<SurgicalProcedure> plan(@AuthenticationPrincipal Identity actor,@Valid @RequestBody Plan input){
        var result=service.plan(actor,input);
        return ResponseEntity.created(URI.create("/api/v1/surgeries/"+result.surgery().id())).cacheControl(CacheControl.noStore()).body(result);
    }
    @PutMapping("/{id}/schedule")
    ResponseEntity<SurgicalProcedure> schedule(@AuthenticationPrincipal Identity actor,@PathVariable @Positive long id,@Valid @RequestBody Reschedule input){
        return response(service.reschedule(actor,id,input));
    }
    @PutMapping("/{id}/status")
    ResponseEntity<SurgicalProcedure> status(@AuthenticationPrincipal Identity actor,@PathVariable @Positive long id,@Valid @RequestBody Transition input){
        return response(service.transition(actor,id,input));
    }
    @PostMapping("/{id}/team")
    ResponseEntity<SurgicalProcedure> assign(@AuthenticationPrincipal Identity actor,@PathVariable @Positive long id,@Valid @RequestBody Assign input){
        return response(service.assign(actor,id,input));
    }
    @PutMapping("/{id}/team/{member}/revoke")
    ResponseEntity<SurgicalProcedure> revoke(@AuthenticationPrincipal Identity actor,@PathVariable @Positive long id,@PathVariable @Positive long member,@Valid @RequestBody Revoke input){
        return response(service.revoke(actor,id,member,input));
    }
    @PostMapping("/{id}/preoperative")
    ResponseEntity<SurgicalProcedure> preoperative(@AuthenticationPrincipal Identity actor,@PathVariable @Positive long id,@Valid @RequestBody PreoperativeAssessment input){
        return response(service.preoperative(actor,id,input));
    }
    @PostMapping("/{id}/anesthesia")
    ResponseEntity<SurgicalProcedure> anesthesia(@AuthenticationPrincipal Identity actor,@PathVariable @Positive long id,@Valid @RequestBody AnesthesiaRecord input){
        return response(service.anesthesia(actor,id,input));
    }
    @PostMapping("/{id}/reports")
    ResponseEntity<SurgicalProcedure> report(@AuthenticationPrincipal Identity actor,@PathVariable @Positive long id,@Valid @RequestBody SurgeryReport input){
        return response(service.report(actor,id,input));
    }
    @PostMapping("/{id}/postoperative")
    ResponseEntity<SurgicalProcedure> postoperative(@AuthenticationPrincipal Identity actor,@PathVariable @Positive long id,@Valid @RequestBody PostoperativeRecord input){
        return response(service.postoperative(actor,id,input));
    }
    @PostMapping(value="/{id}/documents",consumes=MediaType.MULTIPART_FORM_DATA_VALUE)
    ResponseEntity<SurgicalProcedure> upload(@AuthenticationPrincipal Identity actor,@PathVariable @Positive long id,
            @RequestParam("file")MultipartFile file,@RequestParam(defaultValue="ATTACHMENT")String category,
            @RequestParam(required=false)String signedBy,@RequestParam(required=false)Instant signedAt)throws IOException{
        return response(service.attach(actor,id,category,file.getOriginalFilename(),file.getBytes(),signedBy,signedAt));
    }
    @GetMapping("/{id}/documents/{document}")
    ResponseEntity<byte[]> download(@AuthenticationPrincipal Identity actor,@PathVariable @Positive long id,@PathVariable @Positive long document){
        var file=service.download(actor,id,document);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).contentType(MediaType.APPLICATION_OCTET_STREAM)
                .header(HttpHeaders.CONTENT_DISPOSITION,ContentDisposition.attachment().filename(file.name(),StandardCharsets.UTF_8).build().toString())
                .header("X-Content-Type-Options","nosniff").body(file.bytes());
    }
    @ExceptionHandler(SurgeryError.class)
    ResponseEntity<ProblemDetail> error(SurgeryError error,HttpServletRequest request){
        var status=HttpStatus.valueOf(error.status);
        return ResponseEntity.status(status).cacheControl(CacheControl.noStore()).contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .body(ApiProblems.create(status,"CIRUGIA_"+error.status,error.getMessage(),request));
    }
    private static <T>ResponseEntity<T> response(T body){return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(body);}
}
