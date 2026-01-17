# Awana UniversalController Refactor

Refactoring the `UniversalController` to match the declarative pattern from `obt_portal`.

## Goal

Transform from the current `viewRenderMap` closure-based approach to the declarative `data[key]=instruction` pattern where:
- Frontend declares what data it needs via URL params
- Backend resolves instructions and returns data
- No business logic in the controller

## Reference

See `/Users/josh/dev/obt_portal/design.md` for the target architecture.

---

## Phase 0: Foundation

**Status:** COMPLETE (2025-01-15)

Add the core declarative infrastructure to `UniversalController`:

1. [x] Add `GrailsApplication` and `SpringSecurityService` injections
2. [x] Add `buildModelFromRequest()` method
3. [x] Add `getInstructionHandlers()` method
4. [x] Add `resolveInstruction()` method
5. [x] Add `extractModelKey()` and `resolveDomain()` helpers
6. [x] Add `invokeServiceMethod()` for service instructions
7. [x] Add new declarative `showView()` action
8. [x] Add logging for debugging (println statements)
9. [x] Test that existing functionality still works
10. [x] Test that new `showView()` action works with data instructions

**Verified:** Model built correctly with `[clubs, clubCount]` keys from `data[clubs]=list:Club&data[clubCount]=count:Club`

---

## viewRenderMap Keys to Refactor

Each phase removes one key from `viewRenderMap` and updates the frontend to use declarative instructions.

### Phase 1: `clubs`
**Status:** COMPLETE (2025-01-15)
**Complexity:** Simple

**Files Updated:**
- `clubs.gsp` - Changed hx-get to use `/universal/showView` with hx-vals
- `_clubs.gsp` - Updated comment
- `_clubBooks.gsp` - Updated back button
- `_clubEdit.gsp` - Updated back button and cancel button
- `_clubStudents.gsp` - Updated back button
- `_clubCreateForm.gsp` - Updated form to use declarative pattern
- `UniversalController.groovy` - Updated save() to support declarative pattern, removed 'clubs' closure

**Pattern:**
```html
hx-get="/universal/showView"
hx-vals='{"template": "clubs/clubs", "data[clubs]": "list:Club", "data[clubCount]": "count:Club"}'
```

---

### Phase 2: `students`
**Status:** COMPLETE (2025-01-15)
**Complexity:** Simple

**Files Updated:**
- `students.gsp` - Changed hx-get to use `/universal/showView` with hx-vals
- `_students.gsp` - Updated comment and back button
- `_clubOverview.gsp` - Updated back button
- `_studentSearch.gsp` - Updated back button
- `_manageHouseholds.gsp` - Updated back button
- `_createHousehold.gsp` - Updated back button and cancel button
- `UniversalController.groovy` - Removed 'students' closure

**Pattern:**
```html
hx-get="/universal/showView"
hx-vals='{"template": "students/students", "data[clubs]": "list:Club", "data[studentCount]": "count:Student"}'
```

---

### Phase 3: `checkin`
**Status:** COMPLETE (2025-01-15)
**Complexity:** Simple

**Files Updated:**
- `checkin.gsp` - Changed hx-get to use `/universal/showView` with hx-vals
- `_checkin.gsp` - Updated comment
- `UniversalController.groovy` - Updated comment, removed 'checkin' closure

**Pattern:**
```html
hx-get="/universal/showView"
hx-vals='{"template": "checkin/checkin", "data[households]": "list:Household"}'
```

---

### Phase 4: `clubCreateForm`
**Status:** COMPLETE (2025-01-15)
**Complexity:** Simple

**Files Updated:**
- `_clubs.gsp` - Updated 2 buttons (Add Club, Create First Club)
- `UniversalController.groovy` - Removed 'clubCreateForm' closure

**Pattern:**
```html
hx-get="/universal/showView"
hx-vals='{"template": "clubs/clubCreateForm"}'
```

---

### Phase 5: `createHousehold`
**Status:** COMPLETE (2025-01-15)
**Complexity:** Simple

**Files Updated:**
- `students.gsp` - Updated Create Household button
- `UniversalController.groovy` - Removed 'createHousehold' closure

**Pattern:**
```html
hx-get="/universal/showView"
hx-vals='{"template": "students/createHousehold"}'
```

---

### Phase 6: `clubEdit`
**Status:** COMPLETE (2025-01-15)
**Complexity:** Simple

**Files Updated:**
- `_clubEdit.gsp` - Updated comment
- `_clubsList.gsp` - Updated edit button
- `_clubs.gsp` - Updated edit button
- `UniversalController.groovy` - Removed 'clubEdit' closure

**Pattern:**
```html
hx-get="/universal/showView?clubId=${club.id}"
hx-vals='{"template": "clubs/clubEdit", "data[club]": "get:Club:clubId"}'
```

---

### Phase 7: `clubStudents`
**Status:** COMPLETE (2025-01-16)
**Complexity:** Medium (has refresh logic)

**Files Updated:**
- `_clubStudents.gsp` - Updated Add/Remove buttons to use `refreshClubId` instead of `clubId` to avoid data binding conflict with Student.club
- `_clubs.gsp` - Navigation button already uses declarative pattern
- `_clubsList.gsp` - Navigation button already uses declarative pattern
- `UniversalController.groovy` - Removed 'clubStudents' closure

**Pattern:**
```html
<!-- Navigation to page -->
hx-get="/universal/showView?clubId=${club.id}"
hx-vals='{"template": "clubs/clubStudents", "data[club]": "get:Club:clubId", "data[allStudents]": "list:Student"}'

<!-- Add/Remove buttons (use refreshClubId to avoid binding conflict) -->
hx-put="/api/universal/Student/${student.id}?domainName=Student&refreshClubId=${club.id}&club.id=${club.id}"
hx-vals='{"template": "clubs/clubStudents", "data[club]": "get:Club:refreshClubId", "data[allStudents]": "list:Student"}'
```

**Notes:** The refresh logic was not needed - Grails/GORM handles association updates automatically when reloading the club via `get:Club:refreshClubId`

---

### Phase 8: `clubBooks`
**Status:** COMPLETE (2025-01-16)
**Complexity:** Medium (has refresh logic)

**Files Updated:**
- `_clubBooks.gsp` - Updated comment, Add/Remove buttons to use declarative pattern with `refreshClubId`, Create Book button
- `_clubs.gsp` - Updated Manage Books navigation button
- `_clubsList.gsp` - Updated Manage Books navigation button
- `_verseCompletion.gsp` - Updated Manage Books navigation button
- `_createBook.gsp` - Updated comment, back button, form POST/PUT, cancel button
- `UniversalController.groovy` - Removed 'clubBooks' closure

**Pattern:**
```html
<!-- Navigation to page -->
hx-get="/universal/showView?clubId=${club.id}"
hx-vals='{"template": "clubs/clubBooks", "data[club]": "get:Club:clubId", "data[allBooks]": "list:Book"}'

<!-- Add/Remove buttons (use refreshClubId to avoid binding conflict) -->
hx-put="/api/universal/Book/${book.id}?domainName=Book&refreshClubId=${club.id}&club.id=${club.id}"
hx-vals='{"template": "clubs/clubBooks", "data[club]": "get:Club:refreshClubId", "data[allBooks]": "list:Book"}'
```

**Notes:** Also updated `_createBook.gsp` which was using `viewType=clubBooks` for navigation and form submissions (Phase 9 frontend update done early)

---

### Phase 9: `createBook`
**Status:** COMPLETE (2025-01-16)
**Complexity:** Simple

**Files Updated:**
- `_createBook.gsp` - Already updated in Phase 8
- `_clubBooks.gsp` - Create Book button already updated in Phase 8
- `UniversalController.groovy` - Removed 'createBook' closure

**Pattern:**
```html
hx-get="/universal/showView?clubId=${club.id}"
hx-vals='{"template": "books/createBook", "data[club]": "get:Club:clubId"}'
```

**Notes:** Frontend was already migrated during Phase 8 when updating `_clubBooks.gsp`

---

### Phase 10: `editBook`
**Status:** COMPLETE (2025-01-16)
**Complexity:** Simple

**Files Updated:**
- `_clubBooks.gsp` - Updated both Edit Book buttons (assigned and available books)
- `UniversalController.groovy` - Added `literal` instruction handler, removed 'editBook' closure

**Pattern:**
```html
hx-get="/universal/showView?bookId=${book.id}&clubId=${club.id}"
hx-vals='{"template": "books/createBook", "data[book]": "get:Book:bookId", "data[club]": "get:Club:clubId", "data[editMode]": "literal:true"}'
```

**Notes:** Added new `literal` instruction handler for static values (e.g., `literal:true`, `literal:false`). This reuses the `createBook` template with `editMode: true`

---

### Phase 11: `manageHouseholds`
**Status:** COMPLETE (2025-01-16)
**Complexity:** Simple

**Files Updated:**
- `students.gsp` - Updated Manage Households navigation button
- `_editHousehold.gsp` - Updated back button and cancel button
- `_createHousehold.gsp` - Updated form POST
- `UniversalController.groovy` - Removed 'manageHouseholds' closure

**Pattern:**
```html
hx-get="/universal/showView"
hx-vals='{"template": "students/manageHouseholds", "data[households]": "list:Household"}'
```

**Notes:** Original closure sorted by name - sorting can be done in GSP if needed

---

### Phase 12: `editHousehold`
**Status:** COMPLETE (2025-01-16)
**Complexity:** Medium (has refresh logic)

**Files Updated:**
- `_editHousehold.gsp` - Updated form PUT
- `_addStudentToHousehold.gsp` - Updated back button, form POST/PUT, cancel button
- `_manageHouseholds.gsp` - Updated edit button
- `UniversalController.groovy` - Removed 'editHousehold' closure

**Pattern:**
```html
<!-- Navigation -->
hx-get="/universal/showView?householdId=${household.id}"
hx-vals='{"template": "students/editHousehold", "data[household]": "get:Household:householdId"}'

<!-- Form submissions use refreshHouseholdId -->
hx-put="/api/universal/Household/${household.id}?domainName=Household&refreshHouseholdId=${household.id}"
hx-vals='{"template": "students/editHousehold", "data[household]": "get:Household:refreshHouseholdId"}'
```

**Notes:** Also updated `_addStudentToHousehold.gsp` which references both `editHousehold` and `editStudent` viewTypes

---

### Phase 13: `addStudentToHousehold`
**Status:** COMPLETE (2025-01-16)
**Complexity:** Medium (has refresh logic)

**Files Updated:**
- `_editHousehold.gsp` - Updated "Add Child" button
- `_addStudentToHousehold.gsp` - Already updated in Phase 12
- `UniversalController.groovy` - Removed 'addStudentToHousehold' closure

**Pattern:**
```html
hx-get="/universal/showView?householdId=${household.id}"
hx-vals='{"template": "students/addStudentToHousehold", "data[household]": "get:Household:householdId", "data[clubs]": "list:Club"}'
```

---

### Phase 14: `editStudent`
**Status:** COMPLETE (2025-01-16)
**Complexity:** Simple

**Files Updated:**
- `_editHousehold.gsp` - Updated "Edit" button for students
- `_addStudentToHousehold.gsp` - Updated form PUT for editing existing students
- `UniversalController.groovy` - Removed 'editStudent' closure

**Pattern:**
```html
hx-get="/universal/showView?studentId=${student.id}&householdId=${student.household?.id}"
hx-vals='{"template": "students/addStudentToHousehold", "data[student]": "get:Student:studentId", "data[household]": "get:Household:householdId", "data[clubs]": "list:Club"}'
```

**Notes:** Reuses `addStudentToHousehold` template with student data populated for editing

---

### Phase 15: `calendarSetup`
**Status:** COMPLETE (2025-01-16)
**Complexity:** Medium (needs service method for "most recent calendar")

**Files Updated:**
- `UniversalDataService.groovy` - Added `getMostRecentCalendar()` service method
- `_attendance.gsp` - Updated both calendar setup buttons
- `_calendarSetup.gsp` - Updated comment
- `UniversalController.groovy` - Removed 'calendarSetup' closure

**Pattern:**
```html
hx-get="/universal/showView"
hx-vals='{"template": "attendance/calendarSetup", "data[calendar]": "service:getMostRecentCalendar"}'
```

**Notes:** Added `getMostRecentCalendar()` to UniversalDataService to get most recent Calendar by ID descending

---

### Phase 16: `search`
**Status:** COMPLETE (2025-01-16)
**Complexity:** Medium (has search logic)

**Files Updated:**
- `UniversalDataService.groovy` - Added generic `search(Class, String fields, String searchTerm)` method using GORM criteria builder
- `UniversalController.groovy` - Added `search` and `param` instruction handlers, removed 'search' closure
- `_checkin.gsp` - Updated search input to use declarative pattern

**New Instruction Types Added:**
- `search:DomainClass:field1,field2:searchParamName` - Generic search across any domain
- `param:paramName` - Pass a request parameter value to the model

**Pattern:**
```html
hx-get="/universal/showView"
hx-vals='{"template": "checkin/search", "data[households]": "search:Household:name:familySearch", "data[searchTerm]": "param:familySearch"}'
```

**Notes:** The generic `search` instruction uses GORM criteria builder (not raw HQL) for better compatibility. Can search any domain by any fields. Example: `search:Student:firstName,lastName:q` would search students by first and last name using the `q` parameter

---

### Phase 17: `todaysRoster`
**Status:** COMPLETE (2025-01-16)
**Complexity:** Medium

**Files Updated:**
- `UniversalDataService.groovy` - Added generic `filter(Class, String criteria)` method
- `UniversalController.groovy` - Added `filter` instruction handler, removed 'todaysRoster' closure
- `index.gsp` - Updated Today's Champions section to use declarative pattern
- `_todaysRoster.gsp` - Updated to use `attendances` domain objects instead of pre-transformed maps

**New Instruction Type Added:**
- `filter:DomainClass:field1=value1,field2=value2` - Generic filter with criteria
- Special values: `today` for date fields (filters to current date)

**Pattern:**
```html
hx-get="/universal/showView"
hx-vals='{"template": "shared/todaysRoster", "data[attendances]": "filter:Attendance:attendanceDate=today,present=true"}'
```

**Notes:** The generic `filter` instruction can filter any domain by any criteria. Examples:
- `filter:Attendance:attendanceDate=today,present=true` - today's present students
- `filter:Student:active=true` - active students
- `filter:Club:status=open` - open clubs

---

### Phase 18: `checkInFamily`
**Status:** COMPLETE (2025-01-16)
**Complexity:** High (QR code lookup, attendance map building)

**Files Updated:**
- `UniversalDataService.groovy` - Added generic `findByOrGet(Class, String field, value)` method
- `UniversalController.groovy` - Added `findByOrGet` and `date` instruction handlers, removed 'checkInFamily' closure
- `checkin.gsp` - Updated JavaScript `loadFamily()` to use declarative pattern
- `_familyCheckIn.gsp` - Updated to use `todaysAttendances` list instead of pre-built `attendanceMap`

**New Instruction Types Added:**
- `findByOrGet:DomainClass:field:paramName` - Tries findBy{Field} first, then get(id) as fallback
- `date:today` - Returns current date

**Pattern:**
```javascript
htmx.ajax('GET', '/universal/showView', {
    values: {
        template: 'checkin/familyCheckIn',
        qrCode: qrCode,
        'data[household]': 'findByOrGet:Household:qrCode:qrCode',
        'data[todaysAttendances]': 'filter:Attendance:attendanceDate=today',
        'data[calendar]': 'service:getMostRecentCalendar',
        'data[today]': 'date:today'
    },
    target: '#family-checkin-area',
    swap: 'innerHTML'
});
```

**Notes:** The nested `checkinStudent` calls remain using old pattern (Phase 33). Template now matches attendances to students with: `todaysAttendances?.find { it.student.id == student.id }`

---

### Phase 19: `studentSearch`
**Status:** COMPLETE (2025-01-16)
**Complexity:** High (multiple filter modes)

**Files Updated:**
- `UniversalDataService.groovy` - Enhanced `filter` method to support `week` date value
- `UniversalController.groovy` - Removed 'studentSearch' closure
- `_students.gsp` - Updated 4 filter buttons to use generic declarative pattern
- `_studentList.gsp` - Updated to handle `displayMode` for template-side sorting/filtering
- `students.gsp` - Updated nav search to use `search` instruction

**Pattern (all students):**
```html
hx-vals='{"template": "students/studentList", "data[students]": "list:Student", "data[title]": "literal:All Students"}'
```

**Pattern (top performers - uses displayMode for template-side sorting):**
```html
hx-vals='{"template": "students/studentList", "data[students]": "list:Student", "data[title]": "literal:Top Performers", "data[displayMode]": "literal:topPerformers"}'
```

**Pattern (recent completions - uses filter with week):**
```html
hx-vals='{"template": "students/studentList", "data[completions]": "filter:SectionVerseCompletion:completionDate=week", "data[title]": "literal:Recent Verse Completions", "data[displayMode]": "literal:recentCompletions"}'
```

**Notes:**
- Title sent from frontend via `literal:xxx` - fully declarative
- Domain sent from frontend via existing `list:` and `filter:` instructions
- Complex sorting/filtering (calculated methods) handled in template via `displayMode`
- Enhanced `filter` to support `week` date value (last 7 days)

---

### Phase 20: `verseCompletion`
**Status:** COMPLETE (2025-01-16)
**Complexity:** Medium

**Files Updated:**
- `_verseCompletion.gsp` - Updated to derive primary book from `student.club.books` relationship instead of receiving `book` parameter
- `_clubOverview.gsp` - Updated Verses button to use declarative pattern
- `_sections.gsp` - Updated back button to use declarative pattern
- `verseCompletion.gsp` - Updated hx-trigger load to use declarative pattern
- `_studentList.gsp` - Updated Verses button to use declarative pattern
- `_studentSearch.gsp` - Updated Verses button to use declarative pattern
- `UniversalController.groovy` - Removed 'verseCompletion' closure

**Pattern:**
```html
hx-get="/universal/showView?studentId=${student.id}"
hx-vals='{"template": "books/verseCompletion", "data[selectedStudent]": "get:Student:studentId"}'
```

**Notes:** Template derives primary book from student relationship: `selectedStudent?.club?.books?.findAll { it.isPrimary }`. No book parameter needed from frontend.

---

### Phase 21: `studentProgress`
**Status:** COMPLETE (2025-01-16)
**Complexity:** Simple (no frontend references)

**Files Updated:**
- `UniversalController.groovy` - Removed 'studentProgress' closure

**Pattern:**
```html
hx-get="/universal/showView?studentId=${student.id}"
hx-vals='{"template": "students/studentProgress", "data[student]": "get:Student:studentId"}'
```

**Notes:** No frontend references existed - closure was unused. Template is a placeholder ("coming soon") that only needs student object. Template can call `student.getCompletedSections()`, `student.getAttendancePercentage()` directly if needed in future.

---

### Phase 22: `storeTransaction`
**Status:** COMPLETE (2025-01-16)
**Complexity:** Simple (no frontend references)

**Files Updated:**
- `UniversalController.groovy` - Removed 'storeTransaction' closure

**Pattern:**
```html
hx-get="/universal/showView?studentId=${student.id}"
hx-vals='{"template": "shared/storeTransaction", "data[student]": "get:Student:studentId", "data[action]": "param:action"}'
```

**Notes:** No frontend references existed - closure was unused. Template is a placeholder ("coming soon"). When implemented, store items should come from database via `list:StoreItem` instead of mock data.

---

### Phase 23: `clubOverview`
**Status:** COMPLETE (2025-01-16)
**Complexity:** Medium

**Files Updated:**
- `_students.gsp` - Updated club card click handler to use declarative pattern
- `_clubOverview.gsp` - Updated to derive students from `club.students` relationship
- `UniversalController.groovy` - Removed 'clubOverview' closure

**Pattern:**
```html
hx-get="/universal/showView?clubId=${club.id}"
hx-vals='{"template": "clubs/clubOverview", "data[club]": "get:Club:clubId"}'
```

**Notes:** Template derives students from club relationship: `club?.students?.toList()`. No separate students parameter needed.

---

### Phase 24: `attendanceRecord`
**Status:** COMPLETE (2025-01-16)
**Complexity:** Simple (no frontend references)

**Files Updated:**
- `UniversalController.groovy` - Removed 'attendanceRecord' closure

**Pattern:**
```html
hx-get="/universal/showView?clubId=${club.id}&date=2025-01-16"
hx-vals='{"template": "checkin/attendanceRecord", "data[club]": "get:Club:clubId", "data[clubs]": "list:Club", "data[attendanceRecords]": "filter:Attendance:attendanceDate=param:date"}'
```

**Notes:** No frontend references existed - closure was unused. Template is a placeholder ("coming soon"). When implemented, can filter attendance records by club in template.

---

### Phase 25: `attendance`
**Status:** COMPLETE (2025-01-16)
**Complexity:** HIGH (~200 lines of business logic)

**Files Updated:**
- `_attendance.gsp` - Updated to calculate metrics using domain methods (`Calendar.getAttendanceDates()`, `Student.getAttendancePercentage(calendar)`)
- `attendance.gsp` - Updated to use declarative pattern
- `_attendanceManagement.gsp` - Updated back button to use declarative pattern
- `_calendarSetup.gsp` - Updated back button, cancel button, and form submission to use declarative pattern
- `UniversalController.groovy` - Removed 'attendance' closure (~200 lines)

**Pattern:**
```html
hx-get="/universal/showView"
hx-vals='{"template": "attendance/attendance", "data[calendar]": "service:getMostRecentCalendar", "data[clubs]": "list:Club", "data[totalStudents]": "count:Student"}'
```

**Notes:**
- NO new service methods created - used existing domain methods instead
- `Calendar.getAttendanceDates()` returns all meeting dates in season
- `Student.getAttendancePercentage(calendar)` calculates per-student attendance rate
- Template calculates aggregate metrics:
  - `meetingsCompleted = allMeetingDates.findAll { it <= today }.size()`
  - `avgAttendance = allStudents.sum { it.getAttendancePercentage(calendar) } / allStudents.size()`
  - Club rates calculated inline using `club.students.sum { it.getAttendancePercentage(calendar) }`
- This demonstrates the pattern: pass raw domain data, let template + domain methods handle calculations

---

### Phase 26: `calendarEvents`
**Status:** SKIPPED - JSON Endpoint
**Complexity:** HIGH (returns JSON, complex date/attendance calculations)

**Notes:** This closure returns JSON for FullCalendar, not a template. The declarative template pattern doesn't apply to JSON endpoints. Options:
1. Leave in viewRenderMap (current approach)
2. Move to dedicated controller action
3. Create JSON instruction pattern (adds complexity)

Keeping as-is since it's a fundamentally different use case (AJAX/JSON API vs template rendering).

---

### Phase 27: `sections`
**Status:** COMPLETE (2025-01-16)
**Complexity:** Medium

**Files Updated:**
- `_sections.gsp` - Updated to derive sections, currentSection, and sectionCompletion from domain methods
- `UniversalController.groovy` - Removed 'sections' closure

**Pattern:**
```html
hx-get="/universal/showView?chapterId=${chapter.id}&studentId=${student.id}"
hx-vals='{"template": "books/sections", "data[chapter]": "get:Chapter:chapterId", "data[selectedStudent]": "get:Student:studentId"}'
```

**Notes:**
- Template derives `sections` from `chapter.chapterSections.sort { it.sectionNumber }`
- Template finds `sectionCompletion` via `SectionVerseCompletion.findByStudentAndChapterSection()`
- Supports optional `selectedSectionId` param for section navigation

---

### Phase 28: `chapterSections`
**Status:** COMPLETE (2025-01-16)
**Complexity:** Medium

**Files Updated:**
- `_chapterSections.gsp` - Updated to derive sections and completions from domain methods
- `UniversalController.groovy` - Removed 'chapterSections' closure

**Pattern:**
```html
hx-vals='{"template": "books/chapterSections", "data[chapter]": "get:Chapter:chapterId", "data[student]": "get:Student:studentId"}'
```

**Notes:**
- Template derives `sections` from `chapter.chapterSections.sort { it.sectionNumber }`
- Template builds `completions` map by iterating sections and calling `SectionVerseCompletion.findByStudentAndChapterSection()`

---

### Phase 29: `attendanceManagement`
**Status:** COMPLETE (2025-01-16)
**Complexity:** Simple

**Files Updated:**
- `_attendanceManagement.gsp` - Updated to parse meetingDate from param
- `_attendance.gsp` - Updated JavaScript calls to use declarative pattern
- `UniversalController.groovy` - Removed 'attendanceManagement' closure

**Pattern:**
```javascript
htmx.ajax('GET', '/universal/showView?meetingDate=' + meetingDate, {
    values: { template: 'attendance/attendanceManagement', 'data[meetingDateStr]': 'param:meetingDate' }
})
```

**Notes:** Template parses date from string param or defaults to today

---

### Phase 30: `attendanceClubOverview`
**Status:** NOT STARTED
**Complexity:** Medium (attendance stats calculation)

---

### Phase 31: `attendanceStudentSearch`
**Status:** NOT STARTED
**Complexity:** Medium

---

### Phase 32: `attendanceClubStudents`
**Status:** NOT STARTED
**Complexity:** Medium

---

### Phase 33: `checkinStudent`
**Status:** NOT STARTED
**Complexity:** Medium (date parsing, attendance lookup)

---

### Phase 34: `sidebarClubStudents`
**Status:** NOT STARTED
**Complexity:** Simple

---

### Phase 35: `updateSidebarStats`
**Status:** NOT STARTED
**Complexity:** HIGH (returns JSON, complex calculations)
**Notes:** May need dedicated endpoint or service method

---

## Completion Checklist

- [ ] Phase 0: Foundation complete
- [ ] Phases 1-6: Simple keys removed (no business logic)
- [ ] Phases 7-17: Medium complexity keys removed
- [ ] Phases 18-35: High complexity keys removed
- [ ] `viewRenderMap` completely removed
- [ ] `renderView()` action removed
- [ ] All frontend updated to use declarative pattern
- [ ] Final testing complete

---

## Notes

- SSE functionality (broadcastStudentCheckin) should remain in controller
- Some complex views may need service methods added to `UniversalDataService`
- JSON-returning endpoints (calendarEvents, updateSidebarStats) may need special handling
- Always test after each phase before moving to the next
