# UniversalController Cleanup Phases

This document outlines 7 phases of cleanup for the UniversalController. Each phase addresses a specific improvement area.

**Before starting each phase:**
- Verify changes will not introduce breaking changes
- Ensure changes actually work and won't break other areas
- Confirm the change is actually better than current implementation

**After completing each phase:**
- Double-check your work by testing the affected functionality
- Run the application and verify nothing is broken

---

## Phase 1: Extract SSE Broadcasting Duplication

**Problem:** Lines 245-258 in `save()` and lines 318-331 in `update()` have nearly identical SSE broadcasting code for Attendance check-ins.

**Current Code (duplicated in both methods):**
```groovy
if (instance && domainClass == Attendance) {
    Attendance attendance = (Attendance) instance

    SimpleDateFormat sdf = new SimpleDateFormat('yyyy-MM-dd')
    String todayStr = sdf.format(new Date())
    String attendanceDateStr = sdf.format(attendance.attendanceDate)

    if (todayStr == attendanceDateStr && attendance.present) {
        broadcastStudentCheckin(attendance.student)
    }
}
```

**Solution:** Extract to a private helper method.

**New Code:**
```groovy
/**
 * Broadcast SSE event if this is a today's attendance check-in
 */
private void broadcastIfTodaysCheckin(Object instance, Class domainClass) {
    if (instance && domainClass == Attendance) {
        Attendance attendance = (Attendance) instance

        SimpleDateFormat sdf = new SimpleDateFormat('yyyy-MM-dd')
        String todayStr = sdf.format(new Date())
        String attendanceDateStr = sdf.format(attendance.attendanceDate)

        if (todayStr == attendanceDateStr && attendance.present) {
            broadcastStudentCheckin(attendance.student)
        }
    }
}
```

**Then in save() and update():**
```groovy
def instance = universalDataService.save(domainClass, params)
broadcastIfTodaysCheckin(instance, domainClass)
```

**Verification:**
- [ ] Check-in flow still triggers SSE broadcast on dashboard
- [ ] Update attendance still triggers SSE when marking present today

---

## Phase 2: Remove Dead viewType Parameter

**Problem:** Lines 233 and 305 declare `String viewType = params.viewType` but the variable is never used. This is a remnant from the old `viewRenderMap` pattern.

**Current Code:**
```groovy
def save() {
    String domainName = params.domainName
    String viewType = params.viewType   // <-- front end can pass this  <-- NEVER USED
    ...
}

def update() {
    String domainName = params.domainName
    Long id = params.long('id')
    String viewType = params.viewType   // <-- front end can pass this  <-- NEVER USED
    ...
}
```

**Solution:** Delete the unused `viewType` lines from both methods.

**Verification:**
- [ ] Check no frontend still passes `viewType` parameter (grep for viewType in GSP files)
- [ ] Create, update operations still work normally

---

## Phase 3: Consolidate Domain Resolution Methods

**Problem:** Two methods do similar things:
- `resolveDomain(String name)` at line 632-636 - used by instruction handlers
- `getDomainClass(String domainName)` at line 641-657 - used by REST API actions

**Current Code:**
```groovy
private Class resolveDomain(String name) {
    grailsApplication
        .getDomainClass("awana.${name}")
        ?.clazz
}

private Class getDomainClass(String domainName) {
    if (!domainName) return null

    try {
        String className = "awana.${GrailsNameUtils.getClassName(domainName)}"
        return Class.forName(className)
    } catch (ClassNotFoundException e1) {
        try {
            return Class.forName(GrailsNameUtils.getClassName(domainName))
        } catch (ClassNotFoundException e2) {
            println "WARNING: Domain class not found: ${domainName}"
            return null
        }
    }
}
```

**Analysis:**
- `resolveDomain` uses GrailsApplication (preferred Grails way)
- `getDomainClass` uses raw Class.forName with fallbacks

**Solution:** Keep `resolveDomain` as the primary method (uses GrailsApplication), update it to handle null, rename to `getDomainClass`, remove the old `getDomainClass`.

**New Code:**
```groovy
/**
 * Resolve domain class from string name using GrailsApplication
 */
private Class getDomainClass(String domainName) {
    if (!domainName) return null
    grailsApplication.getDomainClass("awana.${domainName}")?.clazz
}
```

**Verification:**
- [ ] REST API actions (list, show, save, update, delete) still resolve domains correctly
- [ ] Instruction handlers (list:Club, get:Student:id, etc.) still work
- [ ] Test with both simple names (Student) and full names if used anywhere

---

## Phase 4: Remove Debug printlns in showView

**Problem:** Lines 459-468, 476, and 487 have debug println statements that clutter server logs in production.

**Current Code:**
```groovy
def showView() {
    println "=== [NEW PATTERN] showView() called ==="
    println "    template: ${params.template}"
    println "    view: ${params.view}"
    println "    data params: ${params.findAll { k, _ -> k.startsWith('data[') }}"
    ...
    println "    isHtmx: ${isHtmx}"
    println "    model keys: ${model.keySet()}"
    ...
    println "    -> Rendering template: ${params.template}"
    ...
    println "    -> Rendering view: ${params.view}"
}
```

**Solution:** Remove all 7 println statements from `showView()`. The method is stable now and doesn't need debug output.

**Also check:** Line 80-81 in `clubs()` has debug printlns that should be removed:
```groovy
println "=== [PAGE] clubs() action called - renders clubs.gsp skeleton ==="
println "    (GSP will then call /universal/showView via HTMX)"
```

**Verification:**
- [ ] showView() still renders templates correctly
- [ ] Server logs are cleaner
- [ ] No functionality broken

---

## Phase 5: Cache instructionHandlers Map

**Problem:** `getInstructionHandlers()` creates a new Map with 11 closures on EVERY call to `resolveInstruction()`. For a page with 5 data instructions, this creates 5 identical maps.

**Current Code:**
```groovy
private Object resolveInstruction(String instruction) {
    def parts = instruction.split(':')
    def handler = instructionHandlers[parts[0]]  // Creates new map every time!
    ...
}

private Map<String, Closure> getInstructionHandlers() {
    [
        'list'       : { parts -> ... },
        'get'        : { parts -> ... },
        // ... 9 more handlers
    ]
}
```

**Solution:** Make `instructionHandlers` a cached instance property initialized once.

**New Code:**
```groovy
// At class level, after service injections:
private Map<String, Closure> instructionHandlers

private Map<String, Closure> getInstructionHandlers() {
    if (instructionHandlers == null) {
        instructionHandlers = [
            'list'       : { parts -> universalDataService.list(getDomainClass(parts[1])) },
            'get'        : { parts -> universalDataService.getById(getDomainClass(parts[1]), params.long(parts[2] ?: 'id')) },
            // ... rest of handlers
        ]
    }
    return instructionHandlers
}
```

**Note:** Since closures reference `params` which changes per request, lazy initialization is safe but closures still work correctly because `params` is resolved at execution time, not definition time.

**Verification:**
- [ ] All instruction types still work (list, get, count, filter, search, etc.)
- [ ] Multiple data instructions on same page all resolve correctly
- [ ] Memory usage is better (one map instead of N maps per request)

---

## Phase 6: Make index() Consistent with showView Pattern

**Problem:** `index()` at lines 26-53 manually builds model data instead of using the declarative showView pattern like other pages.

**Current Code:**
```groovy
def index() {
    try {
        def studentCount = universalDataService.count(Student)
        def householdCount = universalDataService.count(Household)
        def clubCount = universalDataService.count(Club)
        def clubs = universalDataService.list(Club)
        def households = universalDataService.list(Household)

        [
            studentCount: studentCount,
            householdCount: householdCount,
            clubCount: clubCount,
            clubs: clubs,
            households: households
        ]
    } catch (Exception e) {
        ...
    }
}
```

**Analysis:**
- Other pages (checkin, students, clubs, attendance) just return `[:]` and let GSP use HTMX to call showView
- index.gsp needs data on initial page load for the header stats, unlike other pages

**Decision:** Keep index() as-is. The dashboard is different - it needs data on first render for the header stats display. Converting to showView would require either:
1. Server-side redirect to showView (extra round trip)
2. Client-side HTMX load (flash of empty content)

**Alternative improvement:** At minimum, remove the `households` list which isn't actually used in index.gsp (the GSP uses HTMX to load Today's Roster dynamically).

**Verification:**
- [ ] Check index.gsp to confirm `households` variable is not used
- [ ] If unused, remove `def households = ...` and `households: households` from model
- [ ] Dashboard still loads correctly with header stats

---

## Phase 7: Extend Service Instruction to Support CalendarService

**Problem:** The `service` instruction at lines 605-622 only supports `universalDataService`. CalendarService has useful methods (`getMostRecentCalendar`) that could be called but aren't accessible.

**Current Code:**
```groovy
private Object invokeServiceMethod(String[] parts) {
    String methodName = parts[1]

    def respondsWithMap = universalDataService.metaClass.respondsTo(universalDataService, methodName, Map)
    def respondsNoArgs = universalDataService.metaClass.respondsTo(universalDataService, methodName)

    if (!respondsWithMap && !respondsNoArgs) {
        throw new IllegalArgumentException("Service method not found: ${methodName}")
    }

    if (respondsWithMap) {
        return universalDataService."${methodName}"(params)
    } else {
        return universalDataService."${methodName}"()
    }
}
```

**Analysis:** Currently `service:getMostRecentCalendar` works because `UniversalDataService` has a copy of the method. But we should support calling other services directly.

**Solution:** Support optional service name prefix: `service:serviceName:methodName`
- `service:getMostRecentCalendar` - defaults to universalDataService (backward compatible)
- `service:calendarService:getCalendarEvents` - explicitly calls calendarService

**New Code:**
```groovy
private Object invokeServiceMethod(String[] parts) {
    def service = universalDataService  // default service
    String methodName

    if (parts.length >= 3) {
        // service:serviceName:methodName pattern
        String serviceName = parts[1]
        methodName = parts[2]
        service = getServiceByName(serviceName)
        if (!service) {
            throw new IllegalArgumentException("Service not found: ${serviceName}")
        }
    } else {
        // service:methodName pattern (backward compatible)
        methodName = parts[1]
    }

    def respondsWithMap = service.metaClass.respondsTo(service, methodName, Map)
    def respondsNoArgs = service.metaClass.respondsTo(service, methodName)

    if (!respondsWithMap && !respondsNoArgs) {
        throw new IllegalArgumentException("Service method not found: ${methodName}")
    }

    if (respondsWithMap) {
        return service."${methodName}"(params)
    } else {
        return service."${methodName}"()
    }
}

private Object getServiceByName(String serviceName) {
    switch (serviceName) {
        case 'universalDataService': return universalDataService
        case 'calendarService': return calendarService
        default: return null
    }
}
```

**Verification:**
- [ ] Existing `service:getMostRecentCalendar` calls still work (backward compatible)
- [ ] New pattern `service:calendarService:methodName` works
- [ ] Invalid service names return proper error

---

## Summary

| Phase | Issue | Impact | Risk |
|-------|-------|--------|------|
| 1 | SSE broadcast duplication | Code quality | Low |
| 2 | Dead viewType parameter | Code cleanup | None |
| 3 | Duplicate domain resolution | Code quality | Medium |
| 4 | Debug printlns | Log cleanliness | None |
| 5 | Map recreation per call | Performance | Low |
| 6 | index() inconsistency | Consistency | Low |
| 7 | Service instruction limits | Extensibility | Low |

Recommended order: 2, 4, 1, 3, 5, 6, 7 (lowest risk first)
