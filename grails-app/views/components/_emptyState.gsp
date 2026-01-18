<%--
Empty State Component
Usage: <g:render template="/components/emptyState" model="[
    icon: 'users',
    title: 'No students found',
    subtitle: 'Try a different search or filter.',
    color: 'gray'
]"/>

Parameters:
- icon: Icon name from icon component (optional, default: 'users')
- title: Main message text (required)
- subtitle: Secondary message text (optional)
- color: gray, blue, purple, green (default: gray)
--%>
<g:set var="iconColor" value="${[
    gray: 'text-gray-300',
    blue: 'text-blue-300',
    purple: 'text-purple-300',
    green: 'text-green-300'
][color ?: 'gray']}"/>

<g:set var="textColor" value="${[
    gray: 'text-gray-500',
    blue: 'text-blue-500',
    purple: 'text-purple-500',
    green: 'text-green-500'
][color ?: 'gray']}"/>

<div class="text-center py-8 ${textColor}">
    <div class="mx-auto mb-4 ${iconColor}">
        <g:render template="/components/icon" model="[name: icon ?: 'users', size: 'xl', className: 'mx-auto w-12 h-12']"/>
    </div>
    <p class="text-lg font-medium">${title}</p>
    <g:if test="${subtitle}">
        <p class="text-sm mt-1">${subtitle}</p>
    </g:if>
</div>
