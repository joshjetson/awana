package awana

import grails.gorm.transactions.Transactional
import java.text.SimpleDateFormat

@Transactional(readOnly = true)
class CalendarService {

    UniversalDataService universalDataService

    private static final Map<String, Integer> DAY_MAP = [
        'Sunday': java.util.Calendar.SUNDAY,
        'Monday': java.util.Calendar.MONDAY,
        'Tuesday': java.util.Calendar.TUESDAY,
        'Wednesday': java.util.Calendar.WEDNESDAY,
        'Thursday': java.util.Calendar.THURSDAY,
        'Friday': java.util.Calendar.FRIDAY,
        'Saturday': java.util.Calendar.SATURDAY
    ]

    /**
     * Parse date string from FullCalendar (ISO format)
     * Handles both 'yyyy-MM-dd' and 'yyyy-MM-ddTHH:mm:ss' formats
     */
    Date parseDate(String value) {
        if (!value) return null
        try {
            // split('T')[0] safely handles both formats
            return Date.parse('yyyy-MM-dd', value.split('T')[0])
        } catch (Exception e) {
            println "WARNING: Date parse failed for value: ${value}"
            return null
        }
    }

    /**
     * Get the most recent Calendar (Awana season)
     */
    Calendar getMostRecentCalendar() {
        Calendar.list([sort: 'id', order: 'desc'])?.find()
    }

    /**
     * Get calendar events for FullCalendar display
     * Calculates attendance rates for each meeting date
     *
     * @param startStr Start date string (ISO format from FullCalendar)
     * @param endStr End date string (ISO format from FullCalendar)
     * @param studentId Optional - filter for specific student
     * @param clubId Optional - filter for specific club
     * @return List of event maps for FullCalendar
     */
    List<Map> getCalendarEvents(String startStr, String endStr, Long studentId = null, Long clubId = null) {
        def startDate = parseDate(startStr)
        def endDate = parseDate(endStr)

        // Default to 30 days before/after today if not provided
        if (!startDate || !endDate) {
            use(groovy.time.TimeCategory) {
                startDate = startDate ?: (new Date() - 30.days)
                endDate = endDate ?: (new Date() + 30.days)
            }
        }
        def events = []
        def calendar = getMostRecentCalendar()

        if (!calendar) {
            return events
        }

        def meetingDay = DAY_MAP[calendar.dayOfWeek]
        if (!meetingDay) {
            return events
        }

        // Get student or club for filtering if provided
        def student = studentId ? universalDataService.getById(Student, studentId) : null
        def club = clubId ? universalDataService.getById(Club, clubId) : null
        def sdf = new SimpleDateFormat("yyyy-MM-dd")

        // OPTIMIZATION: Pre-fetch all data in single queries instead of N+1
        def totalStudents = universalDataService.count(Student)
        def allAttendances = Attendance.createCriteria().list {
            between('attendanceDate', calendar.startDate, calendar.endDate)
        }
        // Group attendances by date for O(1) lookup
        def attendancesByDate = allAttendances.groupBy { sdf.format(it.attendanceDate) }

        def cal = java.util.Calendar.getInstance()
        cal.setTime(startDate)

        // Loop through date range finding meeting days
        while (cal.getTime() <= endDate) {
            if (cal.get(java.util.Calendar.DAY_OF_WEEK) == meetingDay) {
                def meetingDate = new Date(cal.getTimeInMillis())

                // Only include dates within the calendar season
                if (meetingDate >= calendar.startDate && meetingDate <= calendar.endDate) {
                    def dateKey = sdf.format(meetingDate)
                    def dateAttendances = attendancesByDate[dateKey] ?: []
                    def eventData = buildEventData(calendar, meetingDate, sdf, student, club, totalStudents, dateAttendances)
                    events << eventData
                }
            }
            cal.add(java.util.Calendar.DAY_OF_MONTH, 1)
        }

        return events
    }

    /**
     * Build event data for a specific meeting date
     * Uses pre-fetched data to avoid N+1 queries
     */
    private Map buildEventData(Calendar calendar, Date meetingDate, SimpleDateFormat sdf, Student student, Club club, int totalStudents, List dateAttendances) {
        def eventTitle = "Awana"
        if (calendar.timeRangeDisplay) {
            eventTitle += " (${calendar.timeRangeDisplay})"
        }

        def eventData = [
            start: sdf.format(meetingDate),
            type: "meeting"
        ]

        if (student) {
            // STUDENT FILTER: Show boolean colors (green/red/gray) for individual student
            buildStudentEventData(eventData, student, dateAttendances)
        } else if (club) {
            // CLUB FILTER: Calculate percentage for specific club
            buildClubEventData(eventData, eventTitle, club, dateAttendances)
        } else {
            // DEFAULT: Calculate percentage for all students
            buildDefaultEventData(eventData, eventTitle, totalStudents, dateAttendances)
        }

        return eventData
    }

    private void buildStudentEventData(Map eventData, Student student, List dateAttendances) {
        // Find this student's attendance in the pre-fetched list
        def attendance = dateAttendances.find { it.student?.id == student.id }

        if (attendance) {
            eventData.title = attendance.present ?
                "${student.firstName} - Present" :
                "${student.firstName} - Absent"
            eventData.className = attendance.present ?
                "awana-event-high" :
                "awana-event-low"
            eventData.present = attendance.present
        } else {
            eventData.title = "${student.firstName} - No Record"
            eventData.className = "awana-event-scheduled"
            eventData.present = null
        }
    }

    private void buildClubEventData(Map eventData, String eventTitle, Club club, List dateAttendances) {
        def clubStudentIds = club.students?.collect { it.id } ?: []
        // Filter pre-fetched attendances for this club's students
        def clubAttendances = dateAttendances.findAll { clubStudentIds.contains(it.student?.id) }
        def presentCount = clubAttendances.count { it.present }

        def attendanceRate = clubStudentIds.size() > 0 ?
            (presentCount / clubStudentIds.size()) * 100 : 0

        eventData.title = "${eventTitle} - ${club.name} ${Math.round(attendanceRate)}%"
        eventData.attendanceRate = attendanceRate
        eventData.className = getAttendanceClassName(attendanceRate)
    }

    private void buildDefaultEventData(Map eventData, String eventTitle, int totalStudents, List dateAttendances) {
        // Use pre-fetched data - no additional queries
        def presentCount = dateAttendances.count { it.present }

        def attendanceRate = totalStudents > 0 ?
            (presentCount / totalStudents) * 100 : 0

        eventData.title = "${eventTitle} ${Math.round(attendanceRate)}%"
        eventData.attendanceRate = attendanceRate
        eventData.className = getAttendanceClassName(attendanceRate)
    }

    private String getAttendanceClassName(Number attendanceRate) {
        if (attendanceRate >= 90) return "awana-event-high"
        if (attendanceRate >= 70) return "awana-event-medium"
        if (attendanceRate > 0) return "awana-event-low"
        return "awana-event-scheduled"
    }

    /**
     * Get club attendance rates for sidebar display
     *
     * @param startStr Start date string (ISO format from FullCalendar)
     * @param endStr End date string (ISO format from FullCalendar)
     * @return Map of club ID to attendance rate percentage
     */
    Map<Long, Integer> getClubAttendanceRates(String startStr, String endStr) {
        def clubAttendanceRates = [:]

        def viewStartDate = parseDate(startStr)
        def viewEndDate = parseDate(endStr)

        if (!viewStartDate || !viewEndDate) {
            return clubAttendanceRates
        }

        def calendar = getMostRecentCalendar()

        if (!calendar) {
            return clubAttendanceRates
        }

        // Determine actual date range (handle monthly view padding)
        def (startDate, endDate) = normalizeViewDateRange(viewStartDate, viewEndDate)

        def meetingDay = DAY_MAP[calendar.dayOfWeek]
        if (!meetingDay) {
            return clubAttendanceRates
        }

        // Get meeting dates in range
        def meetingDates = getMeetingDatesInRange(startDate, endDate, meetingDay, calendar)

        // Calculate rate for each club
        def clubs = universalDataService.list(Club)
        clubs.each { club ->
            def rate = calculateClubAttendanceRate(club, meetingDates)
            clubAttendanceRates[club.id] = rate
        }

        return clubAttendanceRates
    }

    /**
     * Normalize view date range for monthly views
     * FullCalendar's monthly view includes padding days from adjacent months
     */
    private List normalizeViewDateRange(Date viewStartDate, Date viewEndDate) {
        def daysBetween = (viewEndDate.time - viewStartDate.time) / (1000 * 60 * 60 * 24)

        if (daysBetween > 35) {
            // Monthly view - use the actual month from the middle date
            def middleTime = (viewStartDate.time + viewEndDate.time) / 2
            def middleDate = new Date(middleTime as long)
            def cal = java.util.Calendar.getInstance()
            cal.setTime(middleDate)

            // First day of month
            cal.set(java.util.Calendar.DAY_OF_MONTH, 1)
            cal.set(java.util.Calendar.HOUR_OF_DAY, 0)
            cal.set(java.util.Calendar.MINUTE, 0)
            cal.set(java.util.Calendar.SECOND, 0)
            cal.set(java.util.Calendar.MILLISECOND, 0)
            def startDate = cal.getTime()

            // Last day of month
            cal.set(java.util.Calendar.DAY_OF_MONTH, cal.getActualMaximum(java.util.Calendar.DAY_OF_MONTH))
            cal.set(java.util.Calendar.HOUR_OF_DAY, 23)
            cal.set(java.util.Calendar.MINUTE, 59)
            cal.set(java.util.Calendar.SECOND, 59)
            def endDate = cal.getTime()

            return [startDate, endDate]
        }

        // Weekly or daily view - use exact range
        return [viewStartDate, viewEndDate]
    }

    /**
     * Get all meeting dates within a range that fall on the meeting day
     */
    private List<Date> getMeetingDatesInRange(Date startDate, Date endDate, int meetingDay, Calendar calendar) {
        def meetingDates = []
        def cal = java.util.Calendar.getInstance()
        cal.setTime(startDate)

        while (cal.getTime() <= endDate) {
            if (cal.get(java.util.Calendar.DAY_OF_WEEK) == meetingDay) {
                def meetingDate = new Date(cal.getTimeInMillis())
                // Only include dates within the calendar season
                if (meetingDate >= calendar.startDate && meetingDate <= calendar.endDate) {
                    meetingDates.add(meetingDate)
                }
            }
            cal.add(java.util.Calendar.DAY_OF_MONTH, 1)
        }

        return meetingDates
    }

    /**
     * Calculate attendance rate for a club across multiple meeting dates
     * Formula: totalPresentCount / (enrolled × meetings) × 100
     */
    private int calculateClubAttendanceRate(Club club, List<Date> meetingDates) {
        def clubStudents = club.students?.toList() ?: []

        if (clubStudents.isEmpty() || meetingDates.isEmpty()) {
            return 0
        }

        def totalPresentCount = 0
        meetingDates.each { meetingDate ->
            def clubAttendances = Attendance.withCriteria {
                eq('attendanceDate', meetingDate)
                'in'('student', clubStudents)
            }
            totalPresentCount += clubAttendances.count { it.present }
        }

        def totalPossibleAttendances = meetingDates.size() * clubStudents.size()
        return totalPossibleAttendances > 0 ?
            Math.round((totalPresentCount / totalPossibleAttendances) * 100) : 0
    }
}
