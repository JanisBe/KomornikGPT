package com.janis.komornikgpt.group;

import com.janis.komornikgpt.expense.Currency;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

public record UpdateGroupRequest(
        @Size(min = 2, max = 50, message = "Group name must be between 2 and 50 characters") String name,
        String description,
        boolean isPublic,
        @NotNull(message = "Default currency is required") Currency defaultCurrency,
        @NotNull(message = "Currencies are required") List<Currency> currencies,
        @NotNull(message = "Members are required") List<@Valid MemberRequest> members,
        Boolean sendInvitationEmail) {

        public record MemberRequest(
                Long userId,
                String userName,
                @Email @Size(max = 255) String email) {
        }
}
