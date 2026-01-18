<%--
Avatar Component with Initials
Usage: <g:render template="/components/avatar" model="[
    initials: 'JD',
    size: 'md',
    gradient: 'blue-green'
]"/>

Or with entity: <g:render template="/components/avatar" model="[
    firstName: student.firstName,
    lastName: student.lastName,
    size: 'md'
]"/>

Parameters:
- initials: Direct initials string (optional if firstName/lastName provided)
- firstName: First name to extract initial from (optional)
- lastName: Last name to extract initial from (optional)
- size: sm (w-8 h-8), md (w-10 h-10), lg (w-12 h-12), xl (w-16 h-16) (default: md)
- gradient: blue-green, purple-blue, blue-purple (default: blue-green)
- className: Additional CSS classes (optional)
--%>
<g:set var="displayInitials" value="${initials ?: ((firstName?.take(1) ?: '') + (lastName?.take(1) ?: ''))}"/>

<g:set var="sizeClass" value="${[
    sm: 'w-8 h-8 text-xs',
    md: 'w-10 h-10 text-sm',
    lg: 'w-12 h-12 text-base',
    xl: 'w-16 h-16 text-xl'
][size ?: 'md']}"/>

<g:set var="gradientClass" value="${[
    'blue-green': 'from-blue-500 to-green-500',
    'purple-blue': 'from-purple-500 to-blue-500',
    'blue-purple': 'from-blue-500 to-purple-600',
    'green-blue': 'from-green-500 to-blue-500',
    'blue-purple-400': 'from-blue-400 to-purple-500'
][gradient ?: 'blue-green']}"/>

<div class="${sizeClass} bg-gradient-to-br ${gradientClass} rounded-full flex items-center justify-center text-white font-bold ${className ?: ''}">
    ${displayInitials}
</div>
