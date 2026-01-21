# Frontend Refactoring - Reusable Components

---

## MANDATORY Verification Protocol

**This protocol MUST be followed for EVERY change. No exceptions.**

### BEFORE Making Any Changes

#### 1. Understand the Existing Code
- [ ] Read the ENTIRE file being modified
- [ ] Identify the exact HTML/GSP being replaced
- [ ] Document what form fields exist and their `name` attributes
- [ ] Note any JavaScript that depends on element IDs or classes
- [ ] Check for HTMX attributes (hx-get, hx-post, hx-vals, hx-target, hx-indicator)

#### 2. Understand the Component Being Used
- [ ] Read the ENTIRE component file
- [ ] Verify the component's parameter handling matches what's needed
- [ ] Check how the component renders attributes (especially `name`, `id`, `value`)
- [ ] Look for GSP syntax issues:
  - Avoid `${condition ? "attr=\"${value}\"" : ""}` - use `<g:if>` instead
  - Verify string interpolation doesn't break HTML attributes
  - Check that boolean attributes render correctly (required, disabled, checked)
- [ ] Verify the component outputs valid HTML

#### 3. Compare Before and After
- [ ] Write out what the OLD HTML looks like (copy actual rendered output if possible)
- [ ] Write out what the NEW HTML should look like after component renders
- [ ] Verify they are functionally equivalent:
  - Same `name` attributes for form fields
  - Same `id` attributes if JavaScript depends on them
  - Same HTMX attributes with same values
  - Same CSS classes that affect functionality

#### 4. Check for Common Pitfalls
- [ ] Form fields: Will the form submit with correct field names?
- [ ] HTMX: Will hx-vals JSON be valid? Are all data instructions correct?
- [ ] JavaScript: Will any JS break due to missing IDs or changed structure?
- [ ] CSS: Will styling be preserved?
- [ ] Conditional logic: Are g:if/g:else blocks handled correctly?

### AFTER Making Changes

#### 5. Code Review
- [ ] Re-read the modified file to verify syntax is correct
- [ ] Verify no typos in component parameters
- [ ] Check that model maps use correct syntax: `[key: 'value']`
- [ ] Verify closing tags match opening tags

#### 6. Browser Testing (REQUIRED)
- [ ] Load the page in a browser
- [ ] Verify the element renders correctly visually
- [ ] If it's a form: Submit the form and verify it works
- [ ] If it's a button: Click it and verify the action works
- [ ] If it has HTMX: Verify the HTMX request fires correctly
- [ ] Check browser console for JavaScript errors
- [ ] Check network tab for failed requests

#### 7. Sign-Off
Only mark a phase complete after ALL verification steps pass.

---

## Lessons Learned

### Bug #1: touchInput Component Form Field Failure
**Date:** 2026-01-17
**Symptom:** Household creation failed with "name cannot be null"
**Root Cause:** The `_touchInput.gsp` component used inline ternary expressions for attributes:
```gsp
${name ? "name=\"${name}\" id=\"${name}\"" : ""}
```
This GSP pattern can cause attribute rendering issues.

**Fix:** Changed to use proper `<g:if>` tags:
```gsp
<g:if test="${name}">name="${name}" id="${name}"</g:if>
```

**Prevention:** Always use `<g:if>` for conditional attributes in GSP components. Never use inline ternary expressions for HTML attributes.

### Bug #2: HTMX Parameter Inheritance Causing Duplicates
**Date:** 2026-01-17
**Symptom:** HTMX requests fail with 400/500 errors due to duplicate parameters like `[list:Club, list:Club]`
**Root Cause:** Parent page containers used `hx-vals` for initial load, but those values persisted and were inherited by child HTMX elements, causing parameter duplication.

**Example problematic pattern:**
```gsp
<!-- Parent container with hx-vals that persist -->
<div id="clubs-page-content"
     hx-get="/universal/showView"
     hx-vals='{"template": "clubs/clubs", "data[clubs]": "list:Club"}'
     hx-trigger="load">
```

**Fix 1:** Add `hx-disinherit="hx-vals"` to parent containers:
```gsp
<div id="clubs-page-content"
     hx-get="/universal/showView"
     hx-vals='{"template": "clubs/clubs", "data[clubs]": "list:Club"}'
     hx-trigger="load"
     hx-swap="innerHTML"
     hx-disinherit="hx-vals">
```
This tells HTMX: "Use my `hx-vals` for my own request, but don't pass them to child elements."

**Fix 2:** Changed back button to use simple `<a href>` navigation instead of HTMX:
```gsp
<a href="/clubs" class="...">Back to Clubs</a>
```

**Fix 3:** Added defensive handling in controller for duplicate params:
```groovy
def actualInstruction = (instruction instanceof String[] || instruction instanceof List) ? instruction[0] : instruction
```

**Prevention:**
- Always add `hx-disinherit="hx-vals"` to parent containers with `hx-trigger="load"`
- For simple back navigation, use plain `<a href>` links instead of HTMX

---

## Components Created

| Component | File | Status |
|-----------|------|--------|
| Icon | `_icon.gsp` | Created, verified |
| Back Button | `_backButton.gsp` | Created, verified |
| Submit Button | `_submitButton.gsp` | Created, needs re-verification |
| Touch Input | `_touchInput.gsp` | FIXED - attribute syntax corrected |
| Touch Select | `_touchSelect.gsp` | FIXED - attribute syntax corrected |
| Empty State | `_emptyState.gsp` | Created, needs verification |
| Avatar | `_avatar.gsp` | Created, needs verification |

---

## Current Status

**CODE REVIEW COMPLETE** - All component syntax verified. Browser testing required.

---

## Code Review Verification (2026-01-17)

### Components Verified ✓

| Component | Syntax Check | Key Verification Points |
|-----------|--------------|------------------------|
| `_icon.gsp` | ✓ PASS | 15 icons, proper `<g:if>/<g:elseif>` chain |
| `_backButton.gsp` | ✓ PASS | JsonOutput for hx-vals, color map, params support |
| `_submitButton.gsp` | ✓ PASS | Color map, icon rendering, indicatorId |
| `_touchInput.gsp` | ✓ FIXED | Uses `<g:if>` for name, placeholder, value, required, disabled |
| `_touchSelect.gsp` | ✓ FIXED | Uses `<g:if>` for required, disabled attributes |
| `_emptyState.gsp` | ✓ PASS | Color maps, icon rendering, optional subtitle |
| `_avatar.gsp` | ✓ PASS | Size/gradient maps, Groovy take() for initials |

### Templates Verified ✓

All 16 templates have been code-reviewed for correct component usage:

| # | Template | Components Used | Syntax |
|---|----------|-----------------|--------|
| 1 | `_createHousehold.gsp` | backButton, touchInput(4x), icon(3x), submitButton | ✓ PASS |
| 2 | `_addStudentToHousehold.gsp` | backButton, icon, submitButton | ✓ PASS |
| 3 | `_editHousehold.gsp` | backButton, icon(3x), avatar, submitButton | ✓ PASS |
| 4 | `_manageHouseholds.gsp` | backButton | ✓ PASS |
| 5 | `_studentSearch.gsp` | backButton, emptyState | ✓ PASS |
| 6 | `_calendarSetup.gsp` | backButton, submitButton | ✓ PASS |
| 7 | `_clubOverview.gsp` | backButton | ✓ PASS |
| 8 | `_clubBooks.gsp` | backButton | ✓ PASS |
| 9 | `_clubStudents.gsp` | backButton | ✓ PASS |
| 10 | `_clubEdit.gsp` | backButton | ✓ PASS |
| 11 | `_attendanceClubStudents.gsp` | backButton | ✓ PASS |
| 12 | `_attendanceStudentList.gsp` | backButton, emptyState | ✓ PASS |
| 13 | `_createBook.gsp` | backButton | ✓ PASS |
| 14 | `_studentList.gsp` | avatar, emptyState | ✓ PASS |
| 15 | `_checkinStudent.gsp` | avatar, submitButton | ✓ PASS |
| 16 | `_search.gsp` (checkin) | emptyState | ✓ PASS |

---

## Browser Testing Required

**CRITICAL: The following tests must pass before continuing with any additional refactoring.**

### Priority 1: Household Forms (Previously Broken)
- [ ] **Create Household**: Navigate to Students → Create New Household
  - [ ] Fill in Family Name (required field)
  - [ ] Submit form
  - [ ] Verify household is created successfully (no "name cannot be null" error)
- [ ] **Edit Household**: Navigate to Manage Households → Edit a family
  - [ ] Modify family name
  - [ ] Submit form
  - [ ] Verify changes are saved

### Priority 2: Back Button Navigation
- [ ] Test back buttons in at least 3 different templates
- [ ] Verify HTMX navigation works correctly
- [ ] Verify correct template loads after clicking back

### Priority 3: Submit Buttons with Loading Indicators
- [ ] Submit a form and verify loading spinner appears
- [ ] Verify form submits successfully

### Priority 4: Avatar and Empty State Components
- [ ] Navigate to Student List to verify avatars render
- [ ] Search for non-existent student to verify empty state renders

---

## Next Steps

1. **User completes browser testing above**
2. If all tests pass, mark re-verification complete
3. Resume refactoring work only after user approval
