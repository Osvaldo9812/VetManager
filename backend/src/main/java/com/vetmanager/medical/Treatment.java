package com.vetmanager.medical;

import jakarta.validation.constraints.*;

record Treatment(@NotBlank @Size(max=4000) String instructions) {}
