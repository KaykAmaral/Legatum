package com.legatum.demo;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.web.bind.annotation.RequestParam;
import jakarta.validation.constraints.Digits;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.legatum.auth.AuthenticatedUser;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

@RestController
@RequestMapping("/api/demo/families/{familyId}")
class DemoWorkflowController {

    private final DemoWorkflowService workflows;

    DemoWorkflowController(DemoWorkflowService workflows) {
        this.workflows = workflows;
    }

    @GetMapping
    DemoWorkflowService.DemoState state(@AuthenticationPrincipal AuthenticatedUser actor,
            @PathVariable String familyId,@RequestParam(required=false) UUID beneficiaryId) {
        return workflows.state(actor, familyId,beneficiaryId);
    }

    @PostMapping("/assets")
    DemoWorkflowService.DemoState addAsset(@AuthenticationPrincipal AuthenticatedUser actor,
            @PathVariable String familyId, @Valid @RequestBody AssetRequest request) {
        return workflows.addAsset(actor, familyId, request);
    }

    @PutMapping("/allocations")
    DemoWorkflowService.DemoState updateAllocations(@AuthenticationPrincipal AuthenticatedUser actor,
            @PathVariable String familyId, @Valid @RequestBody AllocationRequest request) {
        return workflows.updateAllocations(actor, familyId, request);
    }

    @PostMapping("/documents")
    DemoWorkflowService.DemoState submitDocument(@AuthenticationPrincipal AuthenticatedUser actor,
            @PathVariable String familyId, @Valid @RequestBody DocumentRequest request) {
        return workflows.submitDocument(actor, familyId, request.type());
    }

    @PostMapping("/event/report")
    DemoWorkflowService.DemoState reportEvent(@AuthenticationPrincipal AuthenticatedUser actor,@PathVariable String familyId) {
        return workflows.reportEvent(actor,familyId);
    }

    @PostMapping("/event/acknowledge")
    DemoWorkflowService.DemoState acknowledgeEvent(@AuthenticationPrincipal AuthenticatedUser actor,@PathVariable String familyId,
            @Valid @RequestBody ContactRequest request) {
        return workflows.acknowledgeEvent(actor,familyId,request.channel());
    }

    @PostMapping("/event/receipt")
    DemoWorkflowService.DemoState decideReceipt(@AuthenticationPrincipal AuthenticatedUser actor,@PathVariable String familyId,
            @RequestParam UUID beneficiaryId,@Valid @RequestBody ReceiptRequest request) {
        return workflows.decideReceipt(actor,familyId,beneficiaryId,request.blocked(),request.reason());
    }

    @PostMapping("/review")
    DemoWorkflowService.DemoState review(@AuthenticationPrincipal AuthenticatedUser actor,@PathVariable String familyId,
            @RequestParam UUID beneficiaryId,@Valid @RequestBody ReviewRequest review) {
        return workflows.review(actor,familyId,beneficiaryId,review.decisions(),review.reason());
    }

    @PostMapping("/confirmation")
    DemoWorkflowService.DemoState confirm(@AuthenticationPrincipal AuthenticatedUser actor,@PathVariable String familyId,
            @RequestParam UUID beneficiaryId) {
        return workflows.confirm(actor,familyId,beneficiaryId);
    }

    @PostMapping("/conditions/{action}")
    DemoWorkflowService.DemoState condition(@AuthenticationPrincipal AuthenticatedUser actor,@PathVariable String familyId,
            @PathVariable String action,@RequestParam UUID beneficiaryId,@Valid @RequestBody ConditionRequest body) {
        return workflows.condition(actor,familyId,beneficiaryId,action,body.reason());
    }

    @PostMapping("/operation/request")
    DemoWorkflowService.DemoState requestOperation(@AuthenticationPrincipal AuthenticatedUser actor,
            @PathVariable String familyId, @Valid @RequestBody OperationRequest request) {
        return workflows.requestOperation(actor, familyId, request);
    }

    @PostMapping("/operation/authorize")
    DemoWorkflowService.DemoState authorize(@AuthenticationPrincipal AuthenticatedUser actor,
            @PathVariable String familyId,@RequestParam UUID beneficiaryId) {
        return workflows.operate(actor,familyId,beneficiaryId,false);
    }

    @PostMapping("/operation/execute")
    DemoWorkflowService.DemoState execute(@AuthenticationPrincipal AuthenticatedUser actor,
            @PathVariable String familyId,@RequestParam UUID beneficiaryId) {
        return workflows.operate(actor,familyId,beneficiaryId,true);
    }

    @PostMapping("/operation/d9/prepare")
    DemoWorkflowService.D9Intent prepareD9(@AuthenticationPrincipal AuthenticatedUser actor,
            @PathVariable String familyId,@RequestParam UUID beneficiaryId,
            @RequestBody(required=false) D9PrepareRequest request) {
        return workflows.prepareD9(actor,familyId,beneficiaryId,request==null?null:request.recipientWallet());
    }

    @PostMapping("/operation/d9/settle")
    DemoWorkflowService.D9Intent settleD9(@AuthenticationPrincipal AuthenticatedUser actor,
            @PathVariable String familyId,@RequestParam UUID beneficiaryId) {
        return workflows.settleD9(actor,familyId,beneficiaryId);
    }

    @GetMapping("/operation/d9/intent")
    DemoWorkflowService.D9Intent d9Intent(@AuthenticationPrincipal AuthenticatedUser actor,
            @PathVariable String familyId,@RequestParam UUID beneficiaryId) {
        return workflows.d9Intent(actor,familyId,beneficiaryId);
    }
    @GetMapping("/operation/d9/availability")
    boolean d9Available(@AuthenticationPrincipal AuthenticatedUser actor) {
        return workflows.d9Available(actor);
    }
    record D9PrepareRequest(String recipientWallet) {}

    record AssetRequest(@NotBlank @Size(max = 150) String name,
            @NotBlank @Size(max = 20) String symbol,
            @NotNull @DecimalMin("0.01") BigDecimal quantity,
            @NotNull @DecimalMin("0.01") BigDecimal unitPrice) {}

    record AllocationRequest(@NotEmpty @Size(max=30) List<@NotNull @Valid AllocationItem> allocations) {}
    record AllocationItem(@NotBlank @Size(max = 150) String name,
            @NotBlank @Size(max = 50) String relationship,
            @NotNull @DecimalMin("0.0001") @Digits(integer=3,fraction=4) BigDecimal percentage,
            @jakarta.validation.constraints.Pattern(regexp="[A-Z]{2}") String countryCode,
            @jakarta.validation.constraints.Past LocalDate dateOfBirth) {
        AllocationItem(String name,String relationship,BigDecimal percentage) {
            this(name,relationship,percentage,null,null);
        }
    }
    record DocumentRequest(@NotBlank String type) {}
    record ContactRequest(@NotBlank String channel) {}
    record ReceiptRequest(boolean blocked,@NotBlank @Size(max=500) String reason) {}
    record ReviewRequest(@NotEmpty @Size(max=5) Map<String,@NotBlank String> decisions,@NotBlank @Size(max=500) String reason) {}
    record ConditionRequest(@Size(max=500) String reason) {}
    record OperationRequest(@NotBlank String type, BigDecimal amount, @Size(max = 200) String destination) {}
}
