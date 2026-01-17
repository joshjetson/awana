package awana

import grails.converters.JSON
import grails.core.GrailsApplication
import grails.plugin.springsecurity.SpringSecurityService
import grails.plugin.springsecurity.annotation.Secured
import grails.util.GrailsNameUtils
import org.springframework.http.MediaType
import java.text.SimpleDateFormat

@Secured(['ROLE_USER', 'ROLE_ADMIN'])
class UniversalController {

    UniversalDataService universalDataService
    CalendarService calendarService
    GrailsApplication grailsApplication
    SpringSecurityService springSecurityService

    // SSE Client Management (Phase 3)
    private static final List<PrintWriter> sseClients = Collections.synchronizedList([])

    /**
     * GET /
     * Index page - Awana Club Dashboard
     */
    def index() {
        try {
            // Get all dashboard data in a single transaction for efficiency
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
            println "ERROR: Error loading dashboard data: ${e.message}"
            // Return empty data on error to prevent page crash
            [
                studentCount: 0,
                householdCount: 0,
                clubCount: 0,
                clubs: [],
                households: []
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
        println "=== [PAGE] clubs() action called - renders clubs.gsp skeleton ==="
        println "    (GSP will then call /universal/showView via HTMX)"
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
     * GET /store
     * Awana store page - placeholder for now
     */
    def store() {
        try {
            // Placeholder - could use storeTransaction view or create dedicated store view
            flash.message = "Awana Store coming soon!"
            redirect action: 'index'
        } catch (Exception e) {
            println "ERROR: Error loading store page: ${e.message}"
            flash.error = "Error loading store page"
            redirect action: 'index'
        }
    }

    /**
     * GET /reports  
     * Reports and analytics page - placeholder for now
     */
    def reports() {
        try {
            // Placeholder - could use attendanceRecord view or create dedicated reports view
            flash.message = "Reports and Analytics coming soon!"
            redirect action: 'index'
        } catch (Exception e) {
            println "ERROR: Error loading reports page: ${e.message}"
            flash.error = "Error loading reports page"
            redirect action: 'index'
        }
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
        String domainName = params.domainName
        Class domainClass = getDomainClass(domainName)

        if (!domainClass) {
            render status: 404, text: "Domain class '${domainName}' not found"
            return
        }

        try {
            def instances = universalDataService.list(domainClass)
            render instances as JSON
        } catch (Exception e) {
            println "ERROR: Error listing ${domainName}: ${e.message}"
            render status: 500, text: "Error listing ${domainName}"
        }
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

            if (isHtmxRequest()) {
                // Render template fragment for HTMX
                render(template: 'showDetail', model: [instance: instance, domainName: domainName])
                return
            } else if (isJsonRequest()) {
                render instance as JSON
            } else {
                [instance: instance, domainName: domainName]
            }
        } catch (Exception e) {
            println "ERROR: " + ("Error showing ${domainName} ${id}: ${e.message}")
            render status: 500, text: "Error retrieving ${domainName}"
        }
    }

    /**
     * POST /universal/{domainName}
     * Create new instance
     */
    def save() {
        String domainName = params.domainName
        String viewType = params.viewType   // <-- front end can pass this
        Class domainClass = getDomainClass(domainName)
        
        if (!domainClass) {
            render status: 404, text: "Domain class '${domainName}' not found"
            return
        }

        try {
            def instance = universalDataService.save(domainClass, params)

            // SSE Broadcasting for today's check-ins (Phase 3)
            if (instance && domainClass == Attendance) {
                Attendance attendance = (Attendance) instance

                // Only trigger SSE for TODAY's check-ins
                SimpleDateFormat sdf = new SimpleDateFormat('yyyy-MM-dd')
                String todayStr = sdf.format(new Date())
                String attendanceDateStr = sdf.format(attendance.attendanceDate)

                // Only broadcast if:
                // 1. It's for today's date
                // 2. Student is marked present
                if (todayStr == attendanceDateStr && attendance.present) {
                    broadcastStudentCheckin(attendance.student)
                }
            }

            if (instance) {
                if (isHtmxRequest()) {
                    // NEW PATTERN: declarative template + data instructions
                    if (params.template) {
                        // Handle case where template param is an array (can happen with HTMX merging)
                        String templatePath = params.template instanceof String[] ? params.template[0] : params.template.toString()
                        Map model = buildModelFromRequest()
                        response.setHeader('HX-Trigger', 'showSuccessToast')
                        render template: templatePath, model: model
                        return
                    }
                    // Fallback if no template requested
                    render status: 201, text: "Created successfully"
                    return
                } else if (isJsonRequest()) {
                    render status: 201, contentType: 'application/json', text: (instance as JSON).toString()
                } else {
                    flash.success = "${domainName} created successfully"
                    redirect action: 'show', params: [domainName: domainName, id: instance.id]
                }
            } else {
                if (isHtmxRequest()) {
                    render status: 400, template: 'shared/createError', model: [domainName: domainName, message: "Failed to create ${domainName}"]
                    return
                } else if (isJsonRequest()) {
                    render status: 400, text: "Failed to create ${domainName}"
                } else {
                    flash.error = "Failed to create ${domainName}"
                    redirect action: 'list', params: [domainName: domainName]
                }
            }
        } catch (Exception e) {
            println "ERROR: " + ("Error creating ${domainName}: ${e.message}")
            render status: 500, text: "Error creating ${domainName}"
        }
    }

    /**
     * PUT /universal/{domainName}/{id}
     * Update existing instance
     */
    def update() {
        String domainName = params.domainName
        Long id = params.long('id')
        String viewType = params.viewType   // <-- front end can pass this

        Class domainClass = getDomainClass(domainName)

        if (!domainClass || !id) {
            render status: 404, text: "Domain class '${domainName}' not found or invalid ID"
            return
        }

        try {
            def instance = universalDataService.update(domainClass, id, params)

            // SSE Broadcasting for today's check-ins (Phase 3)
            if (instance && domainClass == Attendance) {
                Attendance attendance = (Attendance) instance

                // Only trigger SSE for TODAY's check-ins
                SimpleDateFormat sdf = new SimpleDateFormat('yyyy-MM-dd')
                String todayStr = sdf.format(new Date())
                String attendanceDateStr = sdf.format(attendance.attendanceDate)

                // Only broadcast if:
                // 1. It's for today's date
                // 2. Student is marked present
                if (todayStr == attendanceDateStr && attendance.present) {
                    broadcastStudentCheckin(attendance.student)
                }
            }

            if (instance) {
                if (isHtmxRequest()) {
                    // NEW PATTERN: declarative template + data instructions
                    if (params.template) {
                        // Handle case where template param is an array (can happen with HTMX merging)
                        String templatePath = params.template instanceof String[] ? params.template[0] : params.template.toString()
                        Map model = buildModelFromRequest()
                        response.setHeader('HX-Trigger', 'showSuccessToast')
                        render template: templatePath, model: model
                        return
                    }
                    // Fallback if no template requested
                    render status: 200, text: "Success"
                    return
                } else if (isJsonRequest()) {
                    render instance as JSON
                } else {
                    flash.success = "${domainName} updated successfully"
                    redirect action: 'show', params: [domainName: domainName, id: id]
                }
            } else {
                render status: 400, text: "Failed to update ${domainName}"
            }
        } catch (Exception e) {
            println "ERROR: " + ("Error updating ${domainName} ${id}: ${e.message}")
            render status: 500, text: "Error updating ${domainName}"
        }
    }


    /**
     * DELETE /universal/{domainName}/{id}
     * Delete instance
     */
    def delete() {
        String domainName = params.domainName
        Long id = params.long('id')
        Class domainClass = getDomainClass(domainName)
        
        if (!domainClass || !id) {
            render status: 404, text: "Domain class '${domainName}' not found or invalid ID"
            return
        }

        try {
            boolean deleted = universalDataService.deleteById(domainClass, id)
            
            if (deleted) {
                if (isHtmxRequest()) {
                    // NEW PATTERN: declarative template + data instructions
                    if (params.template) {
                        // Handle case where template param is an array (can happen with HTMX merging)
                        String templatePath = params.template instanceof String[] ? params.template[0] : params.template.toString()
                        Map model = buildModelFromRequest()
                        response.setHeader('HX-Trigger', 'showSuccessToast')
                        render template: templatePath, model: model
                        return
                    }
                    // Default: show success message
                    render status: 200, template: 'shared/deleteSuccess', model: [domainName: domainName, id: id]
                    return
                } else if (isJsonRequest()) {
                    render status: 204, text: ''
                } else {
                    flash.success = "${domainName} deleted successfully"
                    redirect action: 'list', params: [domainName: domainName]
                }
            } else {
                if (isHtmxRequest()) {
                    render status: 404, template: 'deleteError', model: [domainName: domainName, message: "${domainName} not found"]
                    return
                } else if (isJsonRequest()) {
                    render status: 404, text: "${domainName} not found"
                } else {
                    flash.error = "${domainName} not found or could not be deleted"
                    redirect action: 'list', params: [domainName: domainName]
                }
            }
        } catch (Exception e) {
            println "ERROR: " + ("Error deleting ${domainName} ${id}: ${e.message}")
            render status: 500, text: "Error deleting ${domainName}"
        }
    }

    /**
     * GET /universal/{domainName}/count
     * Get count of instances
     */
    def count() {
        String domainName = params.domainName
        Class domainClass = getDomainClass(domainName)
        
        if (!domainClass) {
            render status: 404, text: "Domain class '${domainName}' not found"
            return
        }

        try {
            def count = universalDataService.count(domainClass)
            render contentType: 'application/json', text: [count: count] as JSON
        } catch (Exception e) {
            println "ERROR: " + ("Error counting ${domainName}: ${e.message}")
            render status: 500, text: "Error counting ${domainName}"
        }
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
        println "=== [NEW PATTERN] showView() called ==="
        println "    template: ${params.template}"
        println "    view: ${params.view}"
        println "    data params: ${params.findAll { k, _ -> k.startsWith('data[') }}"

        boolean isHtmx = isHtmxRequest()
        Map model = buildModelFromRequest()

        println "    isHtmx: ${isHtmx}"
        println "    model keys: ${model.keySet()}"

        // HTMX: fragments only (template param)
        if (isHtmx || params.template) {
            if (!params.template) {
                render status: 400, text: 'HTMX request requires template'
                return
            }
            println "    -> Rendering template: ${params.template}"
            render template: params.template, model: model
            return
        }

        // Non-HTMX: full page only (view param)
        if (!params.view) {
            render status: 400, text: 'Non-HTMX request requires view'
            return
        }

        println "    -> Rendering view: ${params.view}"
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
            model[extractModelKey(key)] = resolveInstruction(instruction)
        }

        return model
    }

    // ==========================================================
    // INSTRUCTION RESOLUTION
    // ==========================================================

    private Map<String, Closure> getInstructionHandlers() {
        [
            'list'       : { parts -> universalDataService.list(resolveDomain(parts[1])) },
            'get'        : { parts -> universalDataService.getById(resolveDomain(parts[1]), params.long(parts[2] ?: 'id')) },
            'count'      : { parts -> universalDataService.count(resolveDomain(parts[1])) },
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
                def domain = resolveDomain(parts[1])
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
                def domain = resolveDomain(parts[1])
                def criteria = parts[2] ?: ''
                universalDataService.filter(domain, criteria)
            },
            // Filter count: filterCount:DomainClass:field1=value1,field2=value2
            // Returns just the count of filtered results (more efficient than filter + .size())
            // Example: filterCount:Attendance:attendanceDate=today,present=true
            'filterCount': { parts ->
                def domain = resolveDomain(parts[1])
                def criteria = parts[2] ?: ''
                universalDataService.filterCount(domain, criteria)
            },
            // Find by field OR get by ID: findByOrGet:DomainClass:field:paramName
            // Tries findBy{Field}(value) first, then get(value) as fallback
            // Example: findByOrGet:Household:qrCode:qrCode
            'findByOrGet': { parts ->
                def domain = resolveDomain(parts[1])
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

    private Object invokeServiceMethod(String[] parts) {
        String methodName = parts[1]

        // Check if method exists (with or without params)
        def respondsWithMap = universalDataService.metaClass.respondsTo(universalDataService, methodName, Map)
        def respondsNoArgs = universalDataService.metaClass.respondsTo(universalDataService, methodName)

        if (!respondsWithMap && !respondsNoArgs) {
            throw new IllegalArgumentException("Service method not found: ${methodName}")
        }

        // Call with params if method accepts them, otherwise call without
        if (respondsWithMap) {
            return universalDataService."${methodName}"(params)
        } else {
            return universalDataService."${methodName}"()
        }
    }

    // ==========================================================
    // DECLARATIVE HELPERS
    // ==========================================================

    private String extractModelKey(String rawKey) {
        rawKey.replace('data[', '').replace(']', '')
    }

    private Class resolveDomain(String name) {
        grailsApplication
            .getDomainClass("awana.${name}")
            ?.clazz
    }

    /**
     * Resolve domain class from string name
     */
    private Class getDomainClass(String domainName) {
        if (!domainName) return null
        
        try {
            // Try with the awana package first
            String className = "awana.${GrailsNameUtils.getClassName(domainName)}"
            return Class.forName(className)
        } catch (ClassNotFoundException e1) {
            try {
                // Try without package as fallback
                return Class.forName(GrailsNameUtils.getClassName(domainName))
            } catch (ClassNotFoundException e2) {
                println "WARNING: " + ("Domain class not found: ${domainName}")
                return null
            }
        }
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
            println "DEBUG: " +"SSE client disconnected: ${e.message}"
        } finally {
            sseClients.remove(writer)
            try {
                writer.close()
            } catch (Exception ignored) {}
        }
    }

    /**
     * Helper method to send SSE events
     */
    private void sseEvent(Map args) {
        String eventType = args.eventType ?: 'message'
        String data = args.data ?: ''

        response.writer.with {
            write("event: ${eventType}\ndata: ${data}\n\n")
            flush()
        }
    }

    /**
     * Broadcast student check-in to all SSE clients (Phase 3)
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