<%--
Submit Button with Loading Indicator
Usage: <g:render template="/components/submitButton" model="[
    text: 'Save Changes',
    icon: 'check',
    color: 'green',
    indicatorId: 'save-indicator'
]"/>

Parameters:
- text: Button text (required)
- icon: Icon name from icon component (optional)
- color: green, blue, purple, red (default: green)
- indicatorId: ID for htmx-indicator (default: submit-indicator)
- className: Additional CSS classes (optional)
--%>
<g:set var="colorClass" value="${[
    green: 'bg-green-600 hover:bg-green-700',
    blue: 'bg-blue-600 hover:bg-blue-700',
    purple: 'bg-purple-600 hover:bg-purple-700',
    red: 'bg-red-600 hover:bg-red-700'
][color ?: 'green']}"/>

<button type="submit"
        class="inline-flex items-center px-6 py-3 text-sm font-medium text-white ${colorClass} rounded-lg transition-colors min-h-[44px] ${className ?: ''}">
    <span id="${indicatorId ?: 'submit-indicator'}" class="htmx-indicator">
        <g:render template="/components/icon" model="[name: 'spinner', size: 'sm', className: 'mr-2']"/>
    </span>
    <g:if test="${icon}">
        <g:render template="/components/icon" model="[name: icon, size: 'sm', className: 'mr-2']"/>
    </g:if>
    ${text}
</button>
