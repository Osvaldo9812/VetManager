package com.vetmanager.laboratory;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

final class LaboratoryDtos {
    private LaboratoryDtos(){}
    enum State {REQUESTED,COLLECTED,PROCESSING,COMPLETED,CANCELLED}
    enum ReviewDecision {ACCEPTED,REQUIRES_CORRECTION}
    enum CatalogKind {LABORATORY,METHOD,SAMPLE_TYPE}
    record Option(String id,String name){}
    record Study(String id,String code,String name,String sampleTypeId){}
    record Test(String id,String studyId,String code,String name){}
    record NameInput(@NotBlank @Size(max=160)String name){}
    record StudyInput(@NotBlank @Pattern(regexp="[A-Z0-9][A-Z0-9_-]{0,39}")String code,
                      @NotBlank @Size(max=160)String name,@Positive long sampleTypeId){}
    record TestInput(@Positive long studyId,@NotBlank @Pattern(regexp="[A-Z0-9][A-Z0-9_-]{0,39}")String code,
                     @NotBlank @Size(max=160)String name){}
    record ReferenceInput(@Positive long testId,@Positive long speciesId,@Positive long methodId,@Positive long laboratoryId,
                          @Min(0)int expectedVersion,@NotNull @Size(max=80)String unit,
                          @Digits(integer=14,fraction=6)BigDecimal lower,@Digits(integer=14,fraction=6)BigDecimal upper,
                          @Size(max=1000)String text){}
    record Reference(String id,String testId,String speciesId,String methodId,String laboratoryId,int version,String unit,
                     @JsonFormat(shape=JsonFormat.Shape.STRING)BigDecimal lower,
                     @JsonFormat(shape=JsonFormat.Shape.STRING)BigDecimal upper,String text){}
    record Context(List<Study> studies,List<Test> tests,List<Option> laboratories,List<Option> methods,
                   List<Option> sampleTypes,List<Option> species,List<Reference> references,
                   List<Option> staff,List<Option> consultations){}
    record OrderInput(@Positive long consultationId,@Positive long studyId,@Positive long methodId,@Positive long laboratoryId,
                      @Positive Long assignedTo,@NotBlank @Size(max=4000)String reason){}
    record Transition(@Min(0)long version,@NotNull State state,@Size(max=255)String reason){}
    record SampleInput(@NotBlank @Size(max=80)String code,@Positive long sampleTypeId,
                       @NotNull @PastOrPresent Instant collectedAt,@Size(max=4000)String notes){}
    record ValueInput(@Positive long testId,@NotBlank @Size(max=1000)String value,@NotNull @Size(max=80)String unit){}
    record ResultInput(@Min(0)int expectedVersion,@NotNull @PastOrPresent Instant observedAt,
                       @NotEmpty @Size(max=100)List<@NotNull @Valid ValueInput> values,
                       @Size(max=4000)String notes,@Size(max=255)String correctionReason){}
    record ReviewInput(@Min(1)int resultVersion,@NotNull ReviewDecision decision,@NotBlank @Size(max=4000)String comment){}
    record Summary(String id,String consultationId,String petId,String patient,String studyId,String methodId,String laboratoryId,String study,String method,String laboratory,
                   String assignedTo,String reason,State state,long version,Instant requestedAt,String speciesId,String sampleTypeId,boolean patientActive){}
    record Sample(String id,String code,String type,Instant collectedAt,String notes,String actor,Instant recordedAt){}
    record Value(String testId,String test,String value,String unit,Reference reference){}
    record Review(ReviewDecision decision,String comment,String veterinarian,Instant reviewedAt){}
    record Result(String id,int version,Instant observedAt,String notes,String correctionReason,String actor,Instant recordedAt,
                  List<Value> values,Review review){}
    record Document(String id,String name,int size,String actor,Instant recordedAt){}
    record Download(String name,byte[] bytes){}
    record Event(String id,String type,String detail,String actor,Instant recordedAt){}
    record Detail(Summary order,boolean canProcess,boolean canCancel,boolean canReview,boolean canAttach,List<Test> tests,
                  List<Sample> samples,List<Result> results,List<Document> documents,List<Event> events){}
}
final class LaboratoryError extends RuntimeException{
    final int status;
    LaboratoryError(int status,String message){super(message);this.status=status;}
}
