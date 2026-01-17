package awana

import grails.converters.JSON
import grails.core.GrailsApplication
import grails.plugin.springsecurity.SpringSecurityService
import grails.plugin.springsecurity.annotation.Secured
import grails.util.GrailsNameUtils
import groovy.time.TimeCategory
import org.springframework.http.MediaType
import java.text.SimpleDateFormat
import java.time.*
import java.time.temporal.ChronoUnit

@Secured(['ROLE_USER', 'ROLE_ADMIN'])
class UniversalController {

    UniversalDataService universalDataService
    GrailsApplication grailsApplication
    SpringSecurityService springSecurityService

    // SSE Client Management (Phase 3)
    private static final List<PrintWriter> sseClients = Collections.synchronizedList([])
    
    def parseDate(String value) {
        if (!value) return null
        try {
            // Handle yyyy-MM-dd format (most common and safest)
            if (value ==~ /^\d{4}-\d{2}-\d{2}$/) {
                return new SimpleDateFormat('yyyy-MM-dd').parse(value)
            }
            // Handle ISO format from FullCalendar (extract date part safely)
            if (value.contains('T') && value.split('T')[0] ==~ /^\d{4}-\d{2}-\d{2}$/) {
                String datePart = value.split('T')[0]
                return new SimpleDateFormat('yyyy-MM-dd').parse(datePart)
            }
            // Handle timestamp format (e.g., 1725426000000)
            if (value ==~ /^\d{13}$/) {
                return new Date(Long.parseLong(value))
            }
            // For everything else, use Groovy's built-in Date.parse() which handles most formats
            return Date.parse(value)
        } catch (Exception e) {
            log.warn("Date parse failed for value: ${value}, error: ${e.message}")
            return null // Return null to let caller handle the fallback
        }
    }
    
    /**
     * Preprocess Calendar params to convert time strings to LocalTime objects
     */
    private Map preprocessCalendarTimeFields(Map params) {
        Map processedParams = new HashMap(params)
        
        // Convert startTime from "HH:mm" string to LocalTime
        if (params.startTime && params.startTime instanceof String) {
            try {
                processedParams.startTime = LocalTime.parse(params.startTime)
            } catch (Exception e) {
                log.warn("Invalid startTime format: ${params.startTime}")
                processedParams.remove('startTime') // Remove invalid value
            }
        }
        
        // Convert endTime from "HH:mm" string to LocalTime  
        if (params.endTime && params.endTime instanceof String) {
            try {
                processedParams.endTime = LocalTime.parse(params.endTime)
            } catch (Exception e) {
                log.warn("Invalid endTime format: ${params.endTime}")
                processedParams.remove('endTime') // Remove invalid value
            }
        }
        
        return processedParams
    }

    /**
     * Dynamic view rendering map using closures
     * Frontend can specify viewType and context to render specific views
     */
    private def viewRenderMap = [
        // 'checkInFamily' - REMOVED: Migrated to declarative pattern (Phase 18)
        // Use: /universal/showView with data[household]=findByOrGet:Household:qrCode:qrCode, data[todaysAttendances]=filter:Attendance:attendanceDate=today, etc.
        // 'studentSearch' - REMOVED: Migrated to declarative pattern (Phase 19)
        // All buttons use generic instructions: data[students]=list:Student, data[title]=literal:xxx, data[displayMode]=literal:xxx
        // Template handles sorting/filtering via displayMode (topPerformers, needsAttention, recentCompletions)
        // 'verseCompletion' - REMOVED: Migrated to declarative pattern (Phase 20)
        // Use: /universal/showView?studentId=X with data[selectedStudent]=get:Student:studentId
        // Template derives primary book from student.club.books relationship
        // 'studentProgress' - REMOVED: Migrated to declarative pattern (Phase 21)
        // Use: /universal/showView?studentId=X with data[student]=get:Student:studentId
        // Template can call student.getCompletedSections(), student.getAttendancePercentage() etc directly
        // 'storeTransaction' - REMOVED: Migrated to declarative pattern (Phase 22)
        // Use: /universal/showView?studentId=X with data[student]=get:Student:studentId, data[action]=param:action
        // Template is placeholder - when implemented, store items should come from database via list:StoreItem
        // 'clubOverview' - REMOVED: Migrated to declarative pattern (Phase 23)
        // Use: /universal/showView?clubId=X with data[club]=get:Club:clubId
        // Template derives students from club.students relationship
        // 'attendanceRecord' - REMOVED: Migrated to declarative pattern (Phase 24)
        // Use: /universal/showView with data[club]=get:Club:clubId, data[clubs]=list:Club,
        //      data[attendanceRecords]=filter:Attendance:attendanceDate=param:date
        // Template is placeholder - when implemented, can filter records by club in template
        // 'clubs' - REMOVED: Migrated to declarative pattern (Phase 1)
        // Use: /universal/showView?template=clubs/clubs&data[clubs]=list:Club&data[clubCount]=count:Club
        // 'attendance' - REMOVED: Migrated to declarative pattern (Phase 25)
        // Use: /universal/showView with data[calendar]=service:getMostRecentCalendar, data[clubs]=list:Club, data[totalStudents]=count:Student
        // Template calculates metrics using Calendar.getAttendanceDates() and Student.getAttendancePercentage(calendar) domain methods
        // 'calendarSetup' - REMOVED: Migrated to declarative pattern (Phase 15)
        // Use: /universal/showView?template=attendance/calendarSetup&data[calendar]=service:getMostRecentCalendar
        'calendarEvents': { params ->
            // Parse date strings from FullCalendar
            def startDate = parseDate(params.start)
            def endDate = parseDate(params.end)
            Long studentId = params.long('studentId') // Check if filtering by specific student
            Long clubId = params.long('clubId') // Check if filtering by specific club
            
            if (!startDate || !endDate) {
                use(TimeCategory) {
                    startDate = startDate ?: (new Date() - 30.days)
                    endDate = endDate ?: (new Date() + 30.days)
                }
            }
            
            def events = []
            
            // Get the most recent Calendar object
            def calendar = Calendar.list([sort: 'id', order: 'desc'])?.find()
            
            if (calendar) {
                // Map day names to Calendar constants
                def dayMap = [
                    'Sunday': java.util.Calendar.SUNDAY,
                    'Monday': java.util.Calendar.MONDAY,
                    'Tuesday': java.util.Calendar.TUESDAY,
                    'Wednesday': java.util.Calendar.WEDNESDAY,
                    'Thursday': java.util.Calendar.THURSDAY,
                    'Friday': java.util.Calendar.FRIDAY,
                    'Saturday': java.util.Calendar.SATURDAY
                ]
                
                def meetingDay = dayMap[calendar.dayOfWeek]
                if (meetingDay) {
                    def cal = java.util.Calendar.getInstance()
                    cal.setTime(startDate)
                    
                    // Get student or club for filtering if provided
                    def student = studentId ? universalDataService.getById(Student, studentId) : null
                    def club = clubId ? universalDataService.getById(Club, clubId) : null
                    
                    // Loop until we go past the end date to ensure we don't miss the last meeting
                    while (cal.getTime() <= endDate) {
                        if (cal.get(java.util.Calendar.DAY_OF_WEEK) == meetingDay) {
                            def meetingDate = new Date(cal.getTimeInMillis())
                            
                            // Only include dates within the calendar season
                            if (meetingDate >= calendar.startDate && meetingDate <= calendar.endDate) {
                                def eventTitle = "Awana"
                                if (calendar.timeRangeDisplay) {
                                    eventTitle += " (${calendar.timeRangeDisplay})"
                                }
                                
                                def sdf = new SimpleDateFormat("yyyy-MM-dd")
                                def eventData = [
                                    start: sdf.format(meetingDate),
                                    type: "meeting"
                                ]
                                
                                if (student) {
                                    // STUDENT FILTER: Show boolean colors (green/red/gray) for individual student
                                    def attendance = student.attendances?.find { att ->
                                        att.attendanceDate && 
                                        sdf.format(att.attendanceDate) == sdf.format(meetingDate)
                                    }
                                    
                                    if (attendance) {
                                        // Student has an attendance record - show if present or absent
                                        eventData.title = attendance.present ? 
                                            "${student.firstName} - Present" : 
                                            "${student.firstName} - Absent"
                                        eventData.className = attendance.present ? 
                                            "awana-event-high" : 
                                            "awana-event-low"
                                        eventData.present = attendance.present
                                    } else {
                                        // No attendance record for this date
                                        eventData.title = "${student.firstName} - No Record"
                                        eventData.className = "awana-event-scheduled"
                                        eventData.present = null
                                    }
                                } else if (club) {
                                    // CLUB FILTER: Calculate percentage for specific club on this specific meeting
                                    def clubStudents = club.students?.toList() ?: []
                                    def clubAttendances = Attendance.withCriteria {
                                        eq('attendanceDate', meetingDate)
                                        'in'('student', clubStudents)
                                    }
                                    def presentCount = clubAttendances.count { it.present }
                                    
                                    def attendanceRate = 0
                                    if (clubStudents.size() > 0) {
                                        attendanceRate = (presentCount / clubStudents.size()) * 100
                                    }
                                    
                                    eventData.title = "${eventTitle} - ${club.name} ${Math.round(attendanceRate)}%"
                                    eventData.attendanceRate = attendanceRate
                                    eventData.className = attendanceRate >= 90 ? "awana-event-high" : 
                                                        attendanceRate >= 70 ? "awana-event-medium" : 
                                                        attendanceRate > 0 ? "awana-event-low" : "awana-event-scheduled"
                                } else {
                                    // DEFAULT: Calculate percentage for this specific meeting
                                    // Get total students and attendances for this specific date
                                    def totalStudents = universalDataService.count(Student)
                                    def dayAttendances = Attendance.findAllByAttendanceDate(meetingDate)
                                    def presentCount = dayAttendances.count { it.present }
                                    
                                    def attendanceRate = 0
                                    if (totalStudents > 0) {
                                        attendanceRate = (presentCount / totalStudents) * 100
                                    }
                                    
                                    eventData.title = "${eventTitle} ${Math.round(attendanceRate)}%"
                                    eventData.attendanceRate = attendanceRate
                                    eventData.className = attendanceRate >= 90 ? "awana-event-high" : 
                                                        attendanceRate >= 70 ? "awana-event-medium" : 
                                                        attendanceRate > 0 ? "awana-event-low" : "awana-event-scheduled"
                                }
                                
                                events << eventData
                            }
                        }
                        cal.add(java.util.Calendar.DAY_OF_MONTH, 1)
                    }
                }
            }
            
            response.contentType = 'application/json'
            render([events: events] as JSON)
            return null // Don't render template
        },
        // 'clubCreateForm' - REMOVED: Migrated to declarative pattern (Phase 4)
        // Use: /universal/showView?template=clubs/clubCreateForm
        // 'clubEdit' - REMOVED: Migrated to declarative pattern (Phase 6)
        // Use: /universal/showView?template=clubs/clubEdit&data[club]=get:Club:clubId&clubId=X
        // 'clubStudents' - REMOVED: Migrated to declarative pattern (Phase 7)
        // Use: /universal/showView?template=clubs/clubStudents&data[club]=get:Club:clubId&data[allStudents]=list:Student&clubId=X
        // Note: Add/Remove buttons use refreshClubId to avoid data binding conflict with Student.club
        // 'clubBooks' - REMOVED: Migrated to declarative pattern (Phase 8)
        // Use: /universal/showView?template=clubs/clubBooks&data[club]=get:Club:clubId&data[allBooks]=list:Book&clubId=X
        // Note: Add/Remove buttons use refreshClubId to avoid data binding conflict with Book.club
        // 'checkin' - REMOVED: Migrated to declarative pattern (Phase 3)
        // Use: /universal/showView?template=checkin/checkin&data[households]=list:Household
        // 'students' - REMOVED: Migrated to declarative pattern (Phase 2)
        // Use: /universal/showView?template=students/students&data[clubs]=list:Club&data[studentCount]=count:Student
        // 'sections' - REMOVED: Migrated to declarative pattern (Phase 27)
        // Use: /universal/showView with data[chapter]=get:Chapter:chapterId, data[selectedStudent]=get:Student:studentId
        // Template derives sections from chapter.chapterSections and finds sectionCompletion via SectionVerseCompletion.findByStudentAndChapterSection
        // 'chapterSections' - REMOVED: Migrated to declarative pattern (Phase 28)
        // Use: /universal/showView with data[chapter]=get:Chapter:chapterId, data[student]=get:Student:studentId
        // Template derives sections from chapter.chapterSections and builds completions map via SectionVerseCompletion.findByStudentAndChapterSection
        // 'createHousehold' - REMOVED: Migrated to declarative pattern (Phase 5)
        // Use: /universal/showView?template=students/createHousehold
        // 'manageHouseholds' - REMOVED: Migrated to declarative pattern (Phase 11)
        // Use: /universal/showView?template=students/manageHouseholds&data[households]=list:Household
        // 'editHousehold' - REMOVED: Migrated to declarative pattern (Phase 12)
        // Use: /universal/showView?template=students/editHousehold&data[household]=get:Household:householdId&householdId=X
        // 'addStudentToHousehold' - REMOVED: Migrated to declarative pattern (Phase 13)
        // Use: /universal/showView?template=students/addStudentToHousehold&data[household]=get:Household:householdId&data[clubs]=list:Club&householdId=X
        // 'editStudent' - REMOVED: Migrated to declarative pattern (Phase 14)
        // Use: /universal/showView?template=students/addStudentToHousehold&data[student]=get:Student:studentId&data[household]=get:Household:householdId&data[clubs]=list:Club&studentId=X&householdId=Y
        // 'search' - REMOVED: Migrated to declarative pattern (Phase 16)
        // Use: /universal/showView?template=checkin/search&data[households]=search:Household:name:familySearch&data[searchTerm]=param:familySearch
        // Note: Uses generic search instruction - can search any domain by any fields
        // 'attendanceManagement' - REMOVED: Migrated to declarative pattern (Phase 29)
        // Use: /universal/showView?meetingDate=YYYY-MM-DD with data[meetingDateStr]=param:meetingDate
        // Template parses date from string or defaults to today
        'attendanceClubOverview': { params ->
            def meetingDate = parseDate(params.meetingDate) ?: new Date()
            def clubs = universalDataService.list(Club)
            
            // Calculate attendance stats for each club
            def attendanceStats = [:]
            clubs.each { club ->
                def studentsInClub = club.students ?: []
                def presentCount = studentsInClub.count { student ->
                    // Find attendance for the specific meeting date
                    def sdf = new SimpleDateFormat('yyyy-MM-dd')
                    def attendance = student.attendances?.find { att -> 
                        att.attendanceDate && meetingDate && 
                        sdf.format(att.attendanceDate) == sdf.format(meetingDate) 
                    }
                    attendance?.present ?: false
                }
                attendanceStats[club.id] = [
                    presentCount: presentCount,
                    attendanceRate: studentsInClub.size() > 0 ? (presentCount / studentsInClub.size()) : 0
                ]
            }
            
            return [
                template: 'attendance/attendanceClubOverview',
                model: [
                    clubs: clubs,
                    meetingDate: meetingDate,
                    attendanceStats: attendanceStats
                ]
            ]
        },
        'attendanceStudentSearch': { params ->
            def searchTerm = params.attendanceSearch?.trim()
            def meetingDate = parseDate(params.meetingDate) ?: new Date()
            
            Map searchResult = universalDataService.listPaginated([
                domainClass: Student,
                params: params,
                searchableFields: ['firstName', 'lastName', 'household.name'],
                defaultSort: 'firstName'
            ])
            
            // Filter by search term if provided
            def students = searchResult.list
            if (searchTerm) {
                students = students.findAll { student ->
                    student.firstName.toLowerCase().contains(searchTerm.toLowerCase()) ||
                    student.lastName.toLowerCase().contains(searchTerm.toLowerCase()) ||
                    student.household.name.toLowerCase().contains(searchTerm.toLowerCase())
                }
            }
            
            return [
                template: 'attendance/attendanceStudentList',
                model: [
                    students: students,
                    meetingDate: meetingDate,
                    searchTerm: searchTerm
                ]
            ]
        },
        'attendanceClubStudents': { params ->
            Long clubId = params.long('clubId')
            def meetingDate = parseDate(params.meetingDate) ?: new Date()
            def club = universalDataService.getById(Club, clubId)
            
            if (!club) {
                throw new IllegalArgumentException("Club not found")
            }
            
            // Calculate club attendance stats
            def studentsInClub = club.students ?: []
            def presentCount = studentsInClub.count { student ->
                // Find attendance for the specific meeting date
                def sdf = new SimpleDateFormat('yyyy-MM-dd')
                def attendance = student.attendances?.find { att -> 
                    att.attendanceDate && meetingDate && 
                    sdf.format(att.attendanceDate) == sdf.format(meetingDate) 
                }
                attendance?.present ?: false
            }
            def attendanceRate = studentsInClub.size() > 0 ? (presentCount / studentsInClub.size()) : 0
            
            return [
                template: 'attendance/attendanceClubStudents',
                model: [
                    club: club,
                    meetingDate: meetingDate,
                    presentCount: presentCount,
                    attendanceRate: attendanceRate
                ]
            ]
        },
        'checkinStudent': { params ->
            Long studentId = params.long('refreshStudentId') ?: params.long('studentId')
            
            // Debug the meetingDate parameter
            log.info("checkinStudent - meetingDate param: '${params.meetingDate}'")
            def meetingDate = parseDate(params.meetingDate)
            if (!meetingDate) {
                log.warn("Failed to parse meetingDate '${params.meetingDate}', using current date")
                meetingDate = new Date()
            }
            log.info("checkinStudent - parsed meetingDate: ${meetingDate}")
            
            def student = universalDataService.getById(Student, studentId)
            
            if (!student) {
                throw new IllegalArgumentException("Student not found")
            }
            
            // Find attendance record for this student on this date
            def sdf = new SimpleDateFormat('yyyy-MM-dd')
            def attendance = student.attendances?.find { att -> 
                att.attendanceDate && meetingDate && 
                sdf.format(att.attendanceDate) == sdf.format(meetingDate) 
            }
            
            // Get the current calendar
            def calendar = Calendar.list([sort: 'id', order: 'desc'])?.find()
            
            return [
                template: 'attendance/checkinStudent',
                model: [
                    student: student,
                    meetingDate: meetingDate,
                    attendance: attendance,
                    calendar: calendar,
                    targetElement: params.targetElement
                ]
            ]
        },
        'sidebarClubStudents': { params ->
            Long clubId = params.long('clubId')
            def club = universalDataService.getById(Club, clubId)
            def startDate = parseDate(params.start)
            def endDate = parseDate(params.end)
            
            if (!club) {
                return [
                    template: 'attendance/sidebarClubStudents',
                    model: [students: [], startDate: startDate, endDate: endDate]
                ]
            }
            
            return [
                template: 'attendance/sidebarClubStudents',
                model: [
                    students: club.students?.sort { it.firstName },
                    club: club,
                    startDate: startDate,
                    endDate: endDate
                ]
            ]
        },
        'updateSidebarStats': { params ->
            // Calculate sidebar stats - for monthly view, use actual month, not calendar display range
            def viewStartDate = parseDate(params.start)
            def viewEndDate = parseDate(params.end)
            
            // Determine if this is a monthly view by checking if date range spans more than 35 days
            def daysBetween = (viewEndDate.time - viewStartDate.time) / (1000 * 60 * 60 * 24)
            
            def startDate, endDate
            if (daysBetween > 35) {
                // This is likely a monthly view - use the actual month from the middle date
                def middleTime = (viewStartDate.time + viewEndDate.time) / 2
                def middleDate = new Date(middleTime as long)
                def cal = java.util.Calendar.getInstance()
                cal.setTime(middleDate)
                
                // Set to first day of this month
                cal.set(java.util.Calendar.DAY_OF_MONTH, 1)
                cal.set(java.util.Calendar.HOUR_OF_DAY, 0)
                cal.set(java.util.Calendar.MINUTE, 0)
                cal.set(java.util.Calendar.SECOND, 0)
                cal.set(java.util.Calendar.MILLISECOND, 0)
                startDate = cal.getTime()
                
                // Set to last day of this month  
                cal.set(java.util.Calendar.DAY_OF_MONTH, cal.getActualMaximum(java.util.Calendar.DAY_OF_MONTH))
                cal.set(java.util.Calendar.HOUR_OF_DAY, 23)
                cal.set(java.util.Calendar.MINUTE, 59)
                cal.set(java.util.Calendar.SECOND, 59)
                endDate = cal.getTime()
            } else {
                // Weekly or daily view - use the exact date range
                startDate = viewStartDate
                endDate = viewEndDate
            }
            
            def clubs = universalDataService.list(Club)
            def calendar = Calendar.list([sort: 'id', order: 'desc'])?.find()
            def clubAttendanceRates = [:]
            

            if (calendar) {
                def dayMap = [
                    'Sunday': java.util.Calendar.SUNDAY,
                    'Monday': java.util.Calendar.MONDAY,
                    'Tuesday': java.util.Calendar.TUESDAY,
                    'Wednesday': java.util.Calendar.WEDNESDAY,
                    'Thursday': java.util.Calendar.THURSDAY,
                    'Friday': java.util.Calendar.FRIDAY,
                    'Saturday': java.util.Calendar.SATURDAY
                ]
                def meetingDay = dayMap[calendar.dayOfWeek]
                
                clubs.each { club ->
                    def clubStudents = club.students?.toList() ?: []
                    if (clubStudents.size() > 0 && meetingDay) {
                        // Count meetings in current view period
                        def viewMeetingDates = []
                        def tempCal = java.util.Calendar.getInstance()
                        tempCal.setTime(startDate)
                        while (tempCal.getTime() <= endDate) {
                            if (tempCal.get(java.util.Calendar.DAY_OF_WEEK) == meetingDay) {
                                def tempMeetingDate = new Date(tempCal.getTimeInMillis())
                                if (tempMeetingDate >= calendar.startDate && tempMeetingDate <= calendar.endDate) {
                                    viewMeetingDates.add(tempMeetingDate)
                                }
                            }
                            tempCal.add(java.util.Calendar.DAY_OF_MONTH, 1)
                        }
                        
                        // Calculate attendance rate using the exact formula: totalPresentCount / (enrolled × meetings) × 100
                        def totalPresentCount = 0
                        viewMeetingDates.each { meetingDate ->
                            def clubAttendances = Attendance.withCriteria {
                                eq('attendanceDate', meetingDate)
                                'in'('student', clubStudents)
                            }
                            totalPresentCount += clubAttendances.count { it.present }
                        }
                        
                        def totalPossibleAttendances = viewMeetingDates.size() * clubStudents.size()
                        def rate = totalPossibleAttendances > 0 ? 
                            Math.round((totalPresentCount / totalPossibleAttendances) * 100) : 0
                        

                        clubAttendanceRates[club.id] = rate
                    } else {
                        clubAttendanceRates[club.id] = 0
                    }
                }
            }
            
            response.contentType = 'application/json'
            render(clubAttendanceRates as JSON)
            return null
        },
        // 'createBook' - REMOVED: Migrated to declarative pattern (Phase 9)
        // Use: /universal/showView?template=books/createBook&data[club]=get:Club:clubId&clubId=X
        // 'editBook' - REMOVED: Migrated to declarative pattern (Phase 10)
        // Use: /universal/showView?template=books/createBook&data[book]=get:Book:bookId&data[club]=get:Club:clubId&data[editMode]=literal:true&bookId=X&clubId=Y
        // 'todaysRoster' - REMOVED: Migrated to declarative pattern (Phase 17)
        // Use: /universal/showView?template=shared/todaysRoster&data[attendances]=filter:Attendance:attendanceDate=today,present=true
    ]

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
            log.error("Error loading dashboard data: ${e.message}", e)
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
        // The actual content is loaded via /renderView?viewType=attendance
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
            log.error("Error loading store page: ${e.message}", e)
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
            log.error("Error loading reports page: ${e.message}", e)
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
        // The actual content is loaded via /renderView?viewType=verseCompletion
        [:]
    }


    /**
     * GET /universal/{domainName}
     * List all instances of a domain class with optional pagination and search
     */
    def list() {
        String domainName = params.domainName
        Class domainClass = getDomainClass(domainName)
        
        if (!domainClass) {
            render status: 404, text: "Domain class '${domainName}' not found"
            return
        }

        try {
            if (params.paginated == 'true') {
                // Advanced paginated listing
                def searchableFields = getSearchableFields(domainClass)
                def result = universalDataService.listPaginated([
                    domainClass: domainClass,
                    params: params,
                    searchableFields: searchableFields,
                    defaultSort: 'id',
                    defaultOrder: 'desc'
                ])
                
                if (isHtmxRequest()) {
                    // Render template fragment for HTMX
                    render(template: 'shared/listTable', model: [result: result, domainName: domainName])
                    return
                } else if (isJsonRequest()) {
                    render result as JSON
                } else {
                    [result: result, domainName: domainName]
                }
            } else {
                // Simple listing
                def instances = universalDataService.list(domainClass)
                
                if (isHtmxRequest()) {
                    // Render template fragment for HTMX
                    render(template: 'shared/listItems', model: [instances: instances, domainName: domainName])
                    return
                } else if (isJsonRequest()) {
                    render instances as JSON
                } else {
                    [instances: instances, domainName: domainName]
                }
            }
        } catch (Exception e) {
            log.error("Error listing ${domainName}: ${e.message}")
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
            log.error("Error showing ${domainName} ${id}: ${e.message}")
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
            // Handle Calendar LocalTime conversion before save
            Map processedParams = (domainClass == Calendar) ? 
                preprocessCalendarTimeFields(params) : params
            
            def instance = universalDataService.save(domainClass, processedParams)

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
                        Map model = buildModelFromRequest()
                        response.setHeader('HX-Trigger', 'showSuccessToast')
                        render template: params.template, model: model
                        return
                    }
                    // OLD PATTERN: viewType + viewRenderMap (deprecated)
                    if (viewType && viewRenderMap.containsKey(viewType)) {
                        def viewClosure = viewRenderMap[viewType]
                        def view = viewClosure(params)
                        response.setHeader('HX-Trigger', 'showSuccessToast')
                        response.setHeader('HX-Trigger-Data', '{"message": "' + domainName + ' created successfully"}')
                        render template: view.template, model: view.model
                        return
                    }
                    // fallback if no view requested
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
            log.error("Error creating ${domainName}: ${e.message}")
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
            // Handle Calendar LocalTime conversion before update
            Map processedParams = (domainClass == Calendar) ? 
                preprocessCalendarTimeFields(params) : params
            
            def instance = universalDataService.update(domainClass, id, processedParams)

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
                        Map model = buildModelFromRequest()
                        response.setHeader('HX-Trigger', 'showSuccessToast')
                        render template: params.template, model: model
                        return
                    }
                    // OLD PATTERN: viewType + viewRenderMap (deprecated)
                    if (viewType && viewRenderMap.containsKey(viewType)) {
                        def viewClosure = viewRenderMap[viewType]
                        def view = viewClosure(params)
                        response.setHeader('HX-Trigger', 'showSuccessToast')
                        response.setHeader('HX-Trigger-Data', '{"message": "' + domainName + ' updated successfully"}')
                        render template: view.template, model: view.model
                        return
                    }
                    // fallback if no view requested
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
            log.error("Error updating ${domainName} ${id}: ${e.message}")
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
                    // For HTMX deletes, typically remove the element from DOM or show success message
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
            log.error("Error deleting ${domainName} ${id}: ${e.message}")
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
            log.error("Error counting ${domainName}: ${e.message}")
            render status: 500, text: "Error counting ${domainName}"
        }
    }

    /**
     * POST /universal/renderView
     * Dynamic view rendering based on frontend instructions
     * @deprecated Use showView() with declarative data instructions instead
     */
    def renderView() {
        println "=== [OLD PATTERN] renderView() called with viewType: ${params.viewType} ==="
        String viewType = params.viewType
        String context = params.context

        if (!viewType) {
            render status: 400, text: "viewType parameter is required"
            return
        }

        try {
            def viewClosure = viewRenderMap[viewType]
            if (viewClosure) {
                def result = viewClosure(params)

                // If closure returns null, it handled its own rendering
                if (result == null) {
                    return
                }

                if (isJsonRequest()) {
                    render result.model as JSON
                } else {
                    // Always render template for SPA approach
                    render template: result.template, model: result.model
                }
            } else {
                render status: 404, text: "Unknown view type: ${viewType}"
            }
        } catch (Exception e) {
            log.error("Error rendering view ${viewType}: ${e.message}", e)
            render status: 500, text: "Error rendering view"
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
                log.warn("Domain class not found: ${domainName}")
                return null
            }
        }
    }

    /**
     * Get searchable fields for a domain class
     * This is a basic implementation - in real app you might want to configure this per domain
     */
    private List<String> getSearchableFields(Class domainClass) {
        def fields = []
        
        // Common searchable fields for most domains
        if (domainClass.declaredFields.find { it.name == 'name' }) {
            fields << 'name'
        }
        if (domainClass.declaredFields.find { it.name == 'username' }) {
            fields << 'username'
        }
        if (domainClass.declaredFields.find { it.name == 'email' }) {
            fields << 'email'
        }
        if (domainClass.declaredFields.find { it.name == 'title' }) {
            fields << 'title'
        }
        if (domainClass.declaredFields.find { it.name == 'description' }) {
            fields << 'description'
        }
        
        return fields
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
            log.debug "SSE client disconnected: ${e.message}"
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