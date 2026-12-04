package com.legatum.demo;

import java.util.List;
import com.legatum.auth.AuthenticatedUser;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
class DemoQueueController {
    private final DemoWorkflowService workflows;
    DemoQueueController(DemoWorkflowService workflows) { this.workflows=workflows; }

    @GetMapping("/api/demo/operations")
    List<DemoWorkflowService.PendingOperation> pending(@AuthenticationPrincipal AuthenticatedUser actor) {
        return workflows.pending(actor);
    }
}
