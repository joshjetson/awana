package awana

import grails.converters.JSON
import grails.core.GrailsApplication
import grails.plugin.springsecurity.SpringSecurityService
import grails.plugin.springsecurity.annotation.Secured
import org.springframework.http.MediaType
import java.text.SimpleDateFormat

@Secured(['ROLE_USER', 'ROLE_ADMIN'])
class UniversalController {

    UniversalDataService universalDataService
    CalendarService calendarService
    GrailsApplication grailsApplication
    SpringSecurityService springSecurityService

    // Cached instruction handlers map (lazy initialized)
    private Map<String, Closure> _instructionHandlers

    // SSE Client Management (Phase 3)
    private static final List<PrintWriter> sseClients = Collections.synchronizedList([])

    /**
     * GET /
     * Index page - Awana Club Dashboard
     */
    def index() {
        try {
            def studentCount = universalDataService.count(Student)
            def householdCount = universalDataService.count(Household)
            def clubCount = universalDataService.count(Club)
            def clubs = universalDataService.list(Club)

            [
                studentCount: studentCount,
                householdCount: householdCount,
                clubCount: clubCount,
                clubs: clubs
            ]
        } catch (Exception e) {
            println "ERROR: Error loading dashboard data: ${e.message}"
            [
                studentCount: 0,
                householdCount: 0,
                clubCount: 0,
                clubs: []
            ]
        }
    }

    /**
     * GET /checkin
     * Family Check-In page - QR code scanning and family display
     */
    def checkin() {
        // This just renders the checkin.gsp page skeleton
        // The actual content is loaded via /universal/showView with declarative data instructions
        [:]
    }

    /**
     * GET /students
     * Student management page
     */
    def students() {
        // This just renders the students.gsp page skeleton
        // The actual content is loaded via /universal/showView with declarative data instructions
        [:]
    }

    /**
     * GET /clubs
     * Club management page - renders clubs.gsp which loads content dynamically
     */
    def clubs() {
        // This just renders the clubs.gsp page skeleton
        // The actual content is loaded via /universal/showView with declarative data instructions
        [:]
    }

    /**
     * GET /attendance
     * Attendance tracking and calendar management page
     */
    def attendance() {
        // This just renders the attendance.gsp page skeleton
        // The actual content is loaded via /universal/showView with declarative data instructions
        [:]
    }

    /**
     * GET /verseCompletion
     * Verse completion page
     */
    def verseCompletion() {
        // This just renders the verseCompletion.gsp page skeleton
        // The actual content is loaded via /universal/showView with declarative data instructions
        [:]
    }

    // ==========================================================
    // CALENDAR API ENDPOINTS (JSON)
    // ==========================================================

    /**
     * GET /universal/calendarEvents
     * Returns calendar events for FullCalendar display
     * Supports filtering by student or club
     */
    def calendarEvents() {
        def events = calendarService.getCalendarEvents(
            params.start,
            params.end,
            params.long('studentId'),
            params.long('clubId')
        )
        render contentType: 'application/json', text: [events: events] as JSON
    }

    /**
     * GET /universal/sidebarStats
     * Returns club attendance rates for sidebar display
     */
    def sidebarStats() {
        def rates = calendarService.getClubAttendanceRates(params.start, params.end)
        render contentType: 'application/json', text: rates as JSON
    }

    /**
     * GET /api/universal/{domainName}
     * REST API endpoint - returns JSON list of all instances
     * For HTMX template rendering, use showView with data[key]=list:DomainClass instead
     */
    def list() {
        executeQuery { domainClass -> universalDataService.list(domainClass) }
    }

    /**
     * GET /universal/{domainName}/{id}
     * Show specific instance
     */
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

    /**
     * POST /universal/{domainName}
     * Create new instance
     */
    def save() {
        executeCrud('create') { domainClass, id ->
            universalDataService.save(domainClass, params)
        }
    }

    /**
     * PUT /universal/{domainName}/{id}
     * Update existing instance
     */
    def update() {
        executeCrud('update') { domainClass, id ->
            universalDataService.update(domainClass, id, params)
        }
    }

    /**
     * DELETE /universal/{domainName}/{id}
     * Delete instance
     */
    def delete() {
        executeCrud('delete') { domainClass, id ->
            universalDataService.deleteById(domainClass, id)
        }
    }

    /**
     * GET /universal/{domainName}/count
     * Get count of instances
     */
    def count() {
        executeQuery { domainClass -> [count: universalDataService.count(domainClass)] }
    }

    // ==========================================================
    // DECLARATIVE VIEW RENDERING (New Pattern from obtPortal)
    // ==========================================================

    /**
     * GET/POST /universal/showView
     * Single render entrypoint using declarative data instructions
     *
     * Frontend declares what data it needs via URL params:
     *   data[key]=instruction
     *
     * Examples:
     *   data[user]=currentUser
     *   data[clubs]=list:Club
     *   data[club]=get:Club:clubId
     *   data[count]=count:Student
     *   data[result]=service:methodName
     */
    def showView() {
        boolean isHtmx = isHtmxRequest()
        Map model = buildModelFromRequest()

        // HTMX: fragments only (template param)
        if (isHtmx || params.template) {
            if (!params.template) {
                render status: 400, text: 'HTMX request requires template'
                return
            }
            render template: params.template, model: model
            return
        }

        // Non-HTMX: full page only (view param)
        if (!params.view) {
            render status: 400, text: 'Non-HTMX request requires view'
            return
        }

        render view: params.view, model: model
    }

    // ==========================================================
    // MODEL CONSTRUCTION (DECLARATIVE)
    // ==========================================================

    private Map buildModelFromRequest() {
        Map model = [:]

        /**
         * data[key]=instruction
         *
         * Examples:
         *   data[user]=currentUser
         *   data[clubs]=list:Club
         *   data[club]=get:Club:clubId
         *   data[count]=count:Student
         *   data[result]=service:methodName
         */
        params.findAll { k, _ -> k.startsWith('data[') }.each { key, instruction ->
            // Handle duplicate parameters (array/list) by using the first value
            def actualInstruction = (instruction instanceof String[] || instruction instanceof List) ? instruction[0] : instruction
            model[extractModelKey(key)] = resolveInstruction(actualInstruction)
        }

        return model
    }

    // ==========================================================
    // INSTRUCTION RESOLUTION
    // ==========================================================

    private Map<String, Closure> getInstructionHandlers() {
        if (_instructionHandlers == null) {
            _instructionHandlers = [
                'list'       : { parts -> universalDataService.list(getDomainClass(parts[1])) },
                'get'        : { parts -> universalDataService.getById(getDomainClass(parts[1]), params.long(parts[2] ?: 'id')) },
                'count'      : { parts -> universalDataService.count(getDomainClass(parts[1])) },
                // Reload user from DB to ensure lazy collections can be loaded
                // springSecurityService.currentUser returns a potentially detached instance
                'currentUser': { parts ->
                    def u = springSecurityService.currentUser
                    u ? User.get(u.id) : null
                },
                'service'    : { parts -> invokeServiceMethod(parts) },
                // Literal values for static data (e.g., literal:true, literal:false, literal:someString)
                'literal'    : { parts ->
                    def value = parts[1]
                    // Convert common boolean strings
                    if (value == 'true') return true
                    if (value == 'false') return false
                    return value
                },
                // Generic search: search:DomainClass:field1,field2:searchParamName
                // Example: search:Household:name:familySearch
                // Example: search:Student:firstName,lastName:q
                'search'     : { parts ->
                    def domain = getDomainClass(parts[1])
                    def fields = parts[2] ?: 'name'
                    def searchParamName = parts[3] ?: 'searchTerm'
                    def searchTerm = params[searchParamName]
                    universalDataService.search(domain, fields, searchTerm)
                },
                // Pass a request parameter value to the model
                // Example: param:familySearch (passes the value of params.familySearch)
                'param'      : { parts ->
                    params[parts[1]] ?: ''
                },
                // Generic filter: filter:DomainClass:field1=value1,field2=value2
                // Special values: "today" for date fields
                // Example: filter:Attendance:attendanceDate=today,present=true
                'filter'     : { parts ->
                    def domain = getDomainClass(parts[1])
                    def criteria = parts[2] ?: ''
                    universalDataService.filter(domain, criteria)
                },
                // Filter count: filterCount:DomainClass:field1=value1,field2=value2
                // Returns just the count of filtered results (more efficient than filter + .size())
                // Example: filterCount:Attendance:attendanceDate=today,present=true
                'filterCount': { parts ->
                    def domain = getDomainClass(parts[1])
                    def criteria = parts[2] ?: ''
                    universalDataService.filterCount(domain, criteria)
                },
                // Find by field OR get by ID: findByOrGet:DomainClass:field:paramName
                // Tries findBy{Field}(value) first, then get(value) as fallback
                // Example: findByOrGet:Household:qrCode:qrCode
                'findByOrGet': { parts ->
                    def domain = getDomainClass(parts[1])
                    def field = parts[2] ?: 'id'
                    def paramName = parts[3] ?: field
                    def value = params[paramName]
                    universalDataService.findByOrGet(domain, field, value)
                },
                // Current date: date:today
                'date'       : { parts ->
                    if (parts[1] == 'today') {
                        return new Date().clearTime()
                    }
                    return null
                }
            ]
        }
        return _instructionHandlers
    }

    private Object resolveInstruction(String instruction) {
        def parts = instruction.split(':')
        def handler = instructionHandlers[parts[0]]

        if (!handler) {
            throw new IllegalArgumentException("Unknown data instruction: ${instruction}")
        }

        handler(parts)
    }

    // ==========================================================
    // SAFE SERVICE METHOD INVOCATION
    // ==========================================================

    /**
     * Invoke a service method dynamically
     * Supports two patterns:
     *   service:methodName - calls universalDataService.methodName() (backward compatible)
     *   service:serviceName:methodName - calls specified service's method
     */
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

        // Check if method exists (with or without params)
        def respondsWithMap = service.metaClass.respondsTo(service, methodName, Map)
        def respondsNoArgs = service.metaClass.respondsTo(service, methodName)

        if (!respondsWithMap && !respondsNoArgs) {
            throw new IllegalArgumentException("Service method not found: ${methodName}")
        }

        // Call with params if method accepts them, otherwise call without
        if (respondsWithMap) {
            return service."${methodName}"(params)
        } else {
            return service."${methodName}"()
        }
    }

    /**
     * Get service instance by name
     */
    private Object getServiceByName(String serviceName) {
        switch (serviceName) {
            case 'universalDataService': return universalDataService
            case 'calendarService': return calendarService
            default: return null
        }
    }

    // ==========================================================
    // DECLARATIVE HELPERS
    // ==========================================================

    private String extractModelKey(String rawKey) {
        rawKey.replace('data[', '').replace(']', '')
    }

    /**
     * Resolve domain class from string name using GrailsApplication
     */
    private Class getDomainClass(String domainName) {
        if (!domainName) return null
        grailsApplication.getDomainClass("awana.${domainName}")?.clazz
    }

    /**
     * Check if this is an HTMX request
     */
    private boolean isHtmxRequest() {
        return request.getHeader('HX-Request') == 'true'
    }

    /**
     * Check if this is a JSON API request (for REST endpoints)
     */
    private boolean isJsonRequest() {
        return params.format == 'json' ||
               request.getHeader('Accept')?.contains('application/json')
    }

    // ==========================================================
    // CRUD OPERATION HELPERS
    // ==========================================================

    /**
     * Execute a CRUD operation with standard validation, error handling, and response
     * @param operationType 'create', 'update', or 'delete'
     * @param operation Closure that performs the actual operation, receives (domainClass, id)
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

    /**
     * Execute a query operation with validation and error handling
     * @param operation Closure that performs the query, receives domainClass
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

    /**
     * SSE (Server-Sent Events) endpoint for real-time updates
     * Phase 3: Client management and broadcasting
     */
    def sse() {
        response.contentType = MediaType.TEXT_EVENT_STREAM_VALUE
        response.characterEncoding = "UTF-8"
        response.setHeader("Cache-Control", "no-cache")
        response.setHeader("Connection", "keep-alive")
        response.setHeader("Access-Control-Allow-Origin", "*")

        PrintWriter writer = response.writer
        sseClients.add(writer)

        try {
            // Send initial connection confirmation
            SimpleDateFormat timeFormat = new SimpleDateFormat('HH:mm:ss')
            String timestamp = timeFormat.format(new Date())
            writer.write("event: heartbeat\ndata: Connected: ${timestamp}\n\n")
            writer.flush()

            // Keep connection alive with periodic heartbeats
            int heartbeatCount = 0
            while (!Thread.currentThread().isInterrupted() && heartbeatCount < 120) { // 2 hours max
                try {
                    Thread.sleep(30000) // 30 second heartbeats
                    heartbeatCount++
                    timestamp = timeFormat.format(new Date())
                    writer.write("event: heartbeat\ndata: Heartbeat: ${timestamp}\n\n")
                    writer.flush()
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt()
                    break
                } catch (Exception e) {
                    // Client likely disconnected
                    break
                }
            }

        } catch (Exception e) {
            println "DEBUG: SSE client disconnected: ${e.message}"
        } finally {
            sseClients.remove(writer)
            try {
                writer.close()
            } catch (Exception ignored) {}
        }
    }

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

    /**
     * Broadcast student check-in to all SSE clients
     */
    static void broadcastStudentCheckin(Student student) {
        String studentName = "${student.firstName} ${student.lastName}"
        println "Broadcasting student check-in: ${studentName}"

        synchronized(sseClients) {
            sseClients.removeAll { client ->
                try {
                    client.write("event: student-checkin\ndata: ${studentName}\n\n")
                    client.flush()
                    return false // Keep client
                } catch (Exception e) {
                    println "Removing dead SSE client: ${e.message}"
                    return true // Remove dead client
                }
            }
        }
    }
}