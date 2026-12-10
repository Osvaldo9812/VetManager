package com.vetmanager.inventory;

import java.math.BigDecimal;
import com.fasterxml.jackson.annotation.JsonFormat;
public record ProductPresentation(String id,String name,String unit,
                                  @JsonFormat(shape=JsonFormat.Shape.STRING)BigDecimal unitsPerPackage){}
