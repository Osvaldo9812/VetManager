package com.vetmanager.laboratory;

import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.List;
import com.vetmanager.common.web.ApiProblems;
import com.vetmanager.laboratory.LaboratoryDtos.*;
import com.vetmanager.security.AuthService.Identity;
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
@RequestMapping("/api/v1/laboratory")
class LaboratoryController {
    private final LaboratoryService service;
    LaboratoryController(LaboratoryService service){this.service=service;}
    @GetMapping("/context")
    ResponseEntity<Context> context(@AuthenticationPrincipal Identity actor){return response(service.context(actor));}
    @PostMapping("/catalog/names/{kind}")
    @ResponseStatus(HttpStatus.CREATED)
    void catalog(@AuthenticationPrincipal Identity actor,@PathVariable CatalogKind kind,@Valid @RequestBody NameInput input){service.catalog(actor,kind,input);}
    @PostMapping("/catalog/studies")
    @ResponseStatus(HttpStatus.CREATED)
    void study(@AuthenticationPrincipal Identity actor,@Valid @RequestBody StudyInput input){service.study(actor,input);}
    @PostMapping("/catalog/tests")
    @ResponseStatus(HttpStatus.CREATED)
    void test(@AuthenticationPrincipal Identity actor,@Valid @RequestBody TestInput input){service.test(actor,input);}
    @PostMapping("/catalog/references")
    @ResponseStatus(HttpStatus.CREATED)
    void reference(@AuthenticationPrincipal Identity actor,@Valid @RequestBody ReferenceInput input){service.reference(actor,input);}
    @GetMapping("/orders")
    ResponseEntity<List<Summary>> history(@AuthenticationPrincipal Identity actor,@RequestParam(required=false)@Positive Long pet,
            @RequestParam(required=false)State state,@RequestParam(defaultValue="0")@Min(0)@Max(100000)int page){
        return response(service.history(actor,pet,state,page));
    }
    @PostMapping("/orders")
    ResponseEntity<Detail> request(@AuthenticationPrincipal Identity actor,@Valid @RequestBody OrderInput input){
        Detail result=service.request(actor,input);
        return ResponseEntity.created(URI.create("/api/v1/laboratory/orders/"+result.order().id())).cacheControl(CacheControl.noStore()).body(result);
    }
    @GetMapping("/orders/{id}")
    ResponseEntity<Detail> detail(@AuthenticationPrincipal Identity actor,@PathVariable @Positive long id){return response(service.detail(actor,id));}
    @PutMapping("/orders/{id}/status")
    ResponseEntity<Detail> transition(@AuthenticationPrincipal Identity actor,@PathVariable @Positive long id,@Valid @RequestBody Transition input){return response(service.transition(actor,id,input));}
    @PostMapping("/orders/{id}/samples")
    ResponseEntity<Detail> sample(@AuthenticationPrincipal Identity actor,@PathVariable @Positive long id,@Valid @RequestBody SampleInput input){return response(service.sample(actor,id,input));}
    @PostMapping("/orders/{id}/results")
    ResponseEntity<Detail> result(@AuthenticationPrincipal Identity actor,@PathVariable @Positive long id,@Valid @RequestBody ResultInput input){return response(service.result(actor,id,input));}
    @PostMapping("/orders/{id}/reviews")
    ResponseEntity<Detail> review(@AuthenticationPrincipal Identity actor,@PathVariable @Positive long id,@Valid @RequestBody ReviewInput input){return response(service.review(actor,id,input));}
    @PostMapping(value="/orders/{id}/documents",consumes=MediaType.MULTIPART_FORM_DATA_VALUE)
    ResponseEntity<Detail> attach(@AuthenticationPrincipal Identity actor,@PathVariable @Positive long id,@RequestParam("file")MultipartFile file)throws IOException{
        return response(service.attach(actor,id,file.getOriginalFilename(),file.getBytes()));
    }
    @GetMapping("/orders/{id}/documents/{document}")
    ResponseEntity<byte[]> download(@AuthenticationPrincipal Identity actor,@PathVariable @Positive long id,@PathVariable @Positive long document){
        var file=service.download(actor,id,document);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).contentType(MediaType.APPLICATION_OCTET_STREAM)
                .header(HttpHeaders.CONTENT_DISPOSITION,ContentDisposition.attachment().filename(file.name(),StandardCharsets.UTF_8).build().toString())
                .header("X-Content-Type-Options","nosniff").body(file.bytes());
    }
    @ExceptionHandler(LaboratoryError.class)
    ResponseEntity<ProblemDetail> error(LaboratoryError error,HttpServletRequest request){
        var status=HttpStatus.valueOf(error.status);
        return ResponseEntity.status(status).cacheControl(CacheControl.noStore()).contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .body(ApiProblems.create(status,"LABORATORIO_"+error.status,error.getMessage(),request));
    }
    private static <T>ResponseEntity<T> response(T body){return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(body);}
}
