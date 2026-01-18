# UniversalController - Refactoring Phases

**Before starting each phase:**
- Verify changes will not introduce breaking changes
- Ensure changes won't break other areas in the codebase
- Confirm the change is actually better than current implementation

**After completing each phase:**
- Double-check your work by testing affected functionality
- Verify the application still works correctly

---

## Phase 1: Consolidate CRUD Operations (HIGH IMPACT)

**Problem:** save(), update(), and delete() have identical before/after logic with only the core operation differing. ~90 lines of repetitive code.

**Pattern observed:**
```
1. Extract domainName, id, domainClass     ← SAME
2. Validate inputs                          ← SAME
3. Try/catch wrapper                        ← SAME
4. >>> THE ACTUAL OPERATION <<<             ← DIFFERENT
5. Broadcast SSE if attendance              ← SAME (save/update)
6. Handle response (HTMX/JSON/redirect)     ← SAME
7. Error handling                           ← SAME
```

**Solution:** Extract to `executeCrud` with closure for the operation.

**New helper methods:**
```groovy
/**
 * Execute a CRUD operation with standard validation, error handling, and response
 */
private void executeCrud(String operationType, Closure operation) {
    String domainName = params.domainName
    Long id = params.long('id')
    Class domainClass = getDomainClass(domainName)

    // Validation
    if (!domainClass) {
        render status: 404, text: "Domain class '${domainName}' not found"
        return
    }
    if (operationType != 'create' && !id) {
        render status: 404, text: "Invalid ID for ${domainName}"
        return
    }

    try {
        def result = operation(domainClass, id)

        // SSE broadcast for attendance (not on delete)
        if (operationType != 'delete' && result) {
            broadcastIfTodaysCheckin(result, domainClass)
        }

        handleCrudResponse(result, domainName, id, operationType)

    } catch (Exception e) {
        println "ERROR: Error during ${operationType} of ${domainName}: ${e.message}"
        render status: 500, text: "Error during ${operationType}"
    }
}

/**
 * Handle CRUD response based on result and request type
 */
private void handleCrudResponse(def result, String domainName, Long id, String operationType) {
    boolean success = operationType == 'delete' ? result : result != null

    if (success) {
        if (isHtmxRequest()) {
            if (renderHtmxTemplate()) return
            render status: operationType == 'create' ? 201 : 200, text: "Success"
        } else if (isJsonRequest()) {
            if (operationType == 'delete') {
                render status: 204, text: ''
            } else {
                render status: operationType == 'create' ? 201 : 200,
                       contentType: 'application/json', text: (result as JSON).toString()
            }
        } else {
            flash.success = "${domainName} ${operationType}d successfully"
            if (operationType == 'delete') {
                redirect action: 'list', params: [domainName: domainName]
            } else {
                redirect action: 'show', params: [domainName: domainName, id: result.id ?: id]
            }
        }
    } else {
        if (isHtmxRequest()) {
            render status: 400, text: "Failed to ${operationType} ${domainName}"
        } else if (isJsonRequest()) {
            render status: 400, text: "Failed to ${operationType} ${domainName}"
        } else {
            flash.error = "Failed to ${operationType} ${domainName}"
            redirect action: 'list', params: [domainName: domainName]
        }
    }
}

/**
 * Render HTMX template response with success toast
 * @return true if rendered, false if no template specified
 */
private boolean renderHtmxTemplate() {
    if (!params.template) return false

    String templatePath = params.template instanceof String[] ?
        params.template[0] : params.template.toString()
    Map model = buildModelFromRequest()
    response.setHeader('HX-Trigger', 'showSuccessToast')
    render template: templatePath, model: model
    return true
}
```

**Simplified CRUD methods:**
```groovy
def save() {
    executeCrud('create') { domainClass, id ->
        universalDataService.save(domainClass, params)
    }
}

def update() {
    executeCrud('update') { domainClass, id ->
        universalDataService.update(domainClass, id, params)
    }
}

def delete() {
    executeCrud('delete') { domainClass, id ->
        universalDataService.deleteById(domainClass, id)
    }
}
```

**Impact:** ~90 lines → ~15 lines for CRUD methods. Single point of change for all CRUD behavior.

**Verification:**
- [ ] Create new Club via form
- [ ] Update existing Club
- [ ] Delete a Club
- [ ] Check-in student (creates Attendance, triggers SSE)
- [ ] Update attendance record
- [ ] Verify HTMX template responses work
- [ ] Verify JSON API responses work

---

## Phase 2: Remove Dead Code

**Before:** Verify these are truly unused by searching the codebase.

**Items to remove:**

1. **`sseEvent()` method** - Never called anywhere. SSE uses direct `writer.write()` calls.

2. **`showDetail` template reference in show()** - Template doesn't exist. Remove the HTMX branch:
   ```groovy
   // REMOVE THIS:
   if (isHtmxRequest()) {
       render(template: 'showDetail', model: [instance: instance, domainName: domainName])
       return
   }
   ```

3. **`store()` action** - Placeholder that just redirects. Not linked from any frontend.

4. **`reports()` action** - Placeholder that just redirects. Not linked from any frontend.

**Impact:** ~40 lines removed.

**Verification:**
- [ ] Grep for `sseEvent` - confirm no usages
- [ ] Grep for `showDetail` - confirm no template exists
- [ ] Grep for `/store` and `/reports` routes - confirm no links
- [ ] Application still runs correctly

---

## Phase 3: Consolidate Query Operations

**Problem:** list() and count() share the same structure:

```groovy
def list() {
    String domainName = params.domainName
    Class domainClass = getDomainClass(domainName)
    if (!domainClass) {
        render status: 404, text: "..."
        return
    }
    try {
        def result = universalDataService.list(domainClass)
        render result as JSON
    } catch (Exception e) {
        println "ERROR: ..."
        render status: 500, text: "..."
    }
}
```

**Solution:** Extract to `executeQuery` helper:

```groovy
/**
 * Execute a query operation with validation and error handling
 */
private void executeQuery(Closure operation) {
    String domainName = params.domainName
    Class domainClass = getDomainClass(domainName)

    if (!domainClass) {
        render status: 404, text: "Domain class '${domainName}' not found"
        return
    }

    try {
        def result = operation(domainClass)
        render contentType: 'application/json', text: result as JSON
    } catch (Exception e) {
        println "ERROR: Error querying ${domainName}: ${e.message}"
        render status: 500, text: "Error querying ${domainName}"
    }
}
```

**Simplified query methods:**
```groovy
def list() {
    executeQuery { domainClass -> universalDataService.list(domainClass) }
}

def count() {
    executeQuery { domainClass -> [count: universalDataService.count(domainClass)] }
}
```

**Impact:** ~35 lines → ~10 lines.

**Verification:**
- [ ] REST API list endpoint still works
- [ ] REST API count endpoint still works

---

## Phase 4: Clean Up Inconsistent Error Logging

**Problem:** Error logging has inconsistent format with unnecessary string concatenation:

```groovy
// Current (inconsistent):
println "ERROR: Error listing ${domainName}: ${e.message}"
println "ERROR: " + ("Error showing ${domainName} ${id}: ${e.message}")
println "ERROR: " + ("Error counting ${domainName}: ${e.message}")
```

**Solution:** After consolidation (Phases 1 & 3), error logging is centralized in `executeCrud` and `executeQuery`. Clean up any remaining instances.

**Verification:**
- [ ] All error logs follow consistent format
- [ ] No unnecessary string concatenation

---

## Phase 5: Simplify show() Action

**Problem:** show() has dead HTMX code and could be cleaner.

**Current issues:**
1. References non-existent `showDetail` template
2. Response type branching could use early returns

**Simplified show():**
```groovy
def show() {
    String domainName = params.domainName
    Long id = params.long('id')
    Class domainClass = getDomainClass(domainName)

    if (!domainClass || !id) {
        render status: 404, text: "Domain class '${domainName}' not found or invalid ID"
        return
    }

    try {
        def instance = universalDataService.getById(domainClass, id)

        if (!instance) {
            render status: 404, text: "${domainName} with ID ${id} not found"
            return
        }

        if (isJsonRequest()) {
            render instance as JSON
            return
        }

        [instance: instance, domainName: domainName]
    } catch (Exception e) {
        println "ERROR: Error showing ${domainName} ${id}: ${e.message}"
        render status: 500, text: "Error retrieving ${domainName}"
    }
}
```

**Verification:**
- [ ] JSON API show endpoint still works
- [ ] Direct browser access still works (if used)

---

## Summary

| Phase | Description | Lines Saved | Priority |
|-------|-------------|-------------|----------|
| 1 | Consolidate CRUD (save/update/delete) | ~75 lines | HIGH |
| 2 | Remove dead code | ~40 lines | HIGH |
| 3 | Consolidate queries (list/count) | ~25 lines | MEDIUM |
| 4 | Clean up error logging | ~5 lines | LOW |
| 5 | Simplify show() | ~10 lines | LOW |

**Total potential reduction:** ~155 lines

**Recommended order:** Phase 2 → Phase 1 → Phase 3 → Phase 5 → Phase 4

Start with dead code removal (safest), then the high-impact CRUD consolidation.
