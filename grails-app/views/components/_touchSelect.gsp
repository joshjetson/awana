<%--
Touch-Optimized Select Component
Usage: <g:render template="/components/touchSelect" model="[
    name: 'club.id',
    label: 'Select Club',
    options: clubs,
    optionKey: 'id',
    optionValue: 'name',
    required: true,
    selected: student.club?.id,
    placeholder: 'Select a club (optional)'
]"/>

Parameters:
- name: Select name attribute (required)
- label: Label text (optional)
- options: Collection of options (required)
- optionKey: Property to use as option value (optional, uses object itself if not specified)
- optionValue: Property to use as option display text (optional, uses object itself if not specified)
- required: Boolean (optional)
- selected: Currently selected value (optional)
- placeholder: Placeholder option text (optional)
- disabled: Boolean (optional)
- helpText: Help text below select (optional)
--%>

<div class="space-y-2">
    <g:if test="${label}">
        <label for="${name}" class="block text-sm font-medium text-gray-700">
            ${label}
            <g:if test="${required}"><span class="text-red-500">*</span></g:if>
        </label>
    </g:if>

    <select name="${name}" id="${name}"
            <g:if test="${required}">required</g:if>
            <g:if test="${disabled}">disabled</g:if>
            class="block w-full px-4 py-4 text-lg
                   border-2 border-gray-300 focus:border-blue-500 focus:ring-blue-200
                   rounded-xl focus:outline-none focus:ring-4 transition-colors
                   ${disabled ? 'bg-gray-100 cursor-not-allowed' : 'bg-white'} min-h-[56px]">
        <g:if test="${placeholder}">
            <option value="">${placeholder}</option>
        </g:if>
        <g:each in="${options}" var="opt">
            <option value="${optionKey ? opt[optionKey] : opt}"
                    ${(selected?.toString() == (optionKey ? opt[optionKey] : opt)?.toString()) ? 'selected' : ''}>
                ${optionValue ? opt[optionValue] : opt}
            </option>
        </g:each>
    </select>

    <g:if test="${helpText}">
        <p class="text-sm text-gray-500">${helpText}</p>
    </g:if>
</div>
