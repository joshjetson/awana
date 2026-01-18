<%--
Simple Student List Template for dynamic loading
Loaded via: /universal/showView with data[students]=list:Student, data[title]=literal:xxx, data[displayMode]=literal:xxx
Display modes: topPerformers (sort by bucks desc, top 10), needsAttention (filter bucks < 5), recentCompletions (extract students from completions)
--%>
<%-- Handle different data sources and display modes --%>
<g:set var="rawStudents" value="${students ?: []}"/>
<g:set var="listTitle" value="${title ?: 'Students'}"/>

<%-- For recentCompletions mode, extract unique students from completions --%>
<g:if test="${displayMode == 'recentCompletions' && completions}">
    <g:set var="rawStudents" value="${completions.collect { it.student }.unique()}"/>
</g:if>

<%-- Apply display mode transformations --%>
<g:set var="studentList" value="${rawStudents}"/>
<g:if test="${displayMode == 'topPerformers'}">
    <g:set var="studentList" value="${rawStudents.sort { -it.calculateTotalBucks() }.take(10)}"/>
</g:if>
<g:if test="${displayMode == 'needsAttention'}">
    <g:set var="studentList" value="${rawStudents.findAll { it.calculateTotalBucks() < 5 }}"/>
</g:if>

<div class="bg-white rounded-xl shadow-lg p-6">
    <div class="flex items-center justify-between mb-6">
        <h2 class="text-xl font-bold text-gray-900">${listTitle}</h2>
        <span class="bg-green-100 text-green-800 px-3 py-1 rounded-full text-sm font-medium">
            ${studentList?.size() ?: 0} students
        </span>
    </div>

    <g:if test="${studentList}">
        <div class="space-y-3">
            <g:each in="${studentList}" var="student">
                <div type="button"
                        hx-get="/universal/showView?studentId=${student.id}"
                        hx-vals='{"template": "books/verseCompletion", "data[selectedStudent]": "get:Student:studentId"}'
                        hx-target="#main-content-area"
                        hx-swap="innerHTML"
                        class="border border-gray-200 rounded-lg p-4 hover:bg-gray-50 cursor-pointer student-card"
                >

                    <div class="flex items-center justify-between">
                        <div class="flex items-center space-x-3">
                            <g:render template="/components/avatar" model="[
                                firstName: student.firstName,
                                lastName: student.lastName,
                                size: 'md'
                            ]"/>
                            <div>
                                <h4 class="font-semibold text-gray-900">${student.firstName} ${student.lastName}</h4>
                                <p class="text-sm text-gray-600">${student.club?.name} • ${student.household?.name}</p>
                            </div>
                        </div>

                        <div class="text-right">
                            <div class="text-lg font-bold text-green-600">
                                ${student.calculateTotalBucks()} bucks
                            </div>
                            <div class="text-xs text-gray-500">
                                ${student.sectionVerseCompletions?.size() ?: 0} verses completed
                            </div>
                        </div>
                    </div>
                </div>
            </g:each>
        </div>
    </g:if>
    <g:else>
        <g:render template="/components/emptyState" model="[
            icon: 'users',
            title: 'No students found',
            subtitle: 'Try a different search or filter.'
        ]"/>
    </g:else>
</div>
