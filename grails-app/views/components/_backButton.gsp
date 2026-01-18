<%--
Back Button Component - Simple navigation
Usage: <g:render template="/components/backButton" model="[
    text: 'Back to Students',
    href: '/students',
    color: 'blue'
]"/>

Parameters:
- text: Button text (required)
- href: URL to navigate to (required) - e.g., '/students', '/clubs', '/attendance'
- color: blue, purple, green (default: blue)
--%>
<g:set var="colorClass" value="${[
    blue: 'text-blue-600 hover:text-blue-800',
    purple: 'text-purple-600 hover:text-purple-800',
    green: 'text-green-600 hover:text-green-800'
][color ?: 'blue']}"/>

<div class="bg-white rounded-xl shadow-lg p-4 mb-6">
    <a href="${href}"
       class="flex items-center space-x-2 ${colorClass} font-medium">
        <g:render template="/components/icon" model="[name: 'back', size: 'md']"/>
        <span>${text}</span>
    </a>
</div>
