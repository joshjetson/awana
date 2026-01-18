<g:render template="/components/backButton" model="[
    text: 'Back to Student Overview',
    href: '/students'
]"/>

<!-- Household Creation Form -->
<div class="bg-white rounded-xl shadow-lg p-6">
    <div class="flex items-center justify-between mb-6">
        <div>
            <h2 class="text-2xl font-bold text-gray-900">Create New Household</h2>
            <p class="text-gray-600">Add a new family with children to the Awana club</p>
        </div>
        <div class="w-16 h-16 bg-gradient-to-br from-green-500 to-blue-500 rounded-lg flex items-center justify-center text-white">
            <g:render template="/components/icon" model="[name: 'users', size: 'xl']"/>
        </div>
    </div>

    <form hx-post="/api/universal/Household?domainName=Household"
          hx-vals='{"template": "students/manageHouseholds", "data[households]": "list:Household"}'
          hx-target="#main-content-area"
          hx-swap="innerHTML"
          hx-indicator="#save-indicator"
          class="space-y-6">

        <!-- Household Information -->
        <div class="bg-gray-50 rounded-lg p-4">
            <h3 class="text-lg font-semibold text-gray-900 mb-4">Household Information</h3>
            
            <div class="grid md:grid-cols-2 gap-4">
                <g:render template="/components/touchInput" model="[
                    name: 'name',
                    label: 'Family Name',
                    placeholder: 'Enter family last name...',
                    required: true
                ]"/>
                <g:render template="/components/touchInput" model="[
                    name: 'phoneNumber',
                    type: 'tel',
                    label: 'Phone Number',
                    placeholder: '(555) 123-4567'
                ]"/>
                <g:render template="/components/touchInput" model="[
                    name: 'email',
                    type: 'email',
                    label: 'Email Address',
                    placeholder: 'family@example.com'
                ]"/>
                <g:render template="/components/touchInput" model="[
                    name: 'address',
                    label: 'Home Address',
                    placeholder: '123 Main St, City, State 12345'
                ]"/>
            </div>
        </div>

        <!-- Children Information -->
        <div class="bg-blue-50 rounded-lg p-4">
            <div class="flex items-center justify-between mb-4">
                <h3 class="text-lg font-semibold text-gray-900">Children</h3>
                <button type="button"
                        onclick="addChildForm()"
                        class="inline-flex items-center px-3 py-2 text-sm font-medium text-blue-600 bg-blue-100 hover:bg-blue-200 rounded-lg transition-colors">
                    <g:render template="/components/icon" model="[name: 'plus', size: 'sm', className: 'mr-2']"/>
                    Add Child
                </button>
            </div>

            <div id="children-container">
                <!-- Initial child form -->
                <div class="child-form bg-white rounded-lg p-4 mb-4 border border-blue-200" data-child-index="0">
                    <div class="flex items-center justify-between mb-3">
                        <h4 class="font-medium text-gray-900">Child #1</h4>
                        <button type="button"
                                onclick="removeChildForm(this)"
                                class="text-red-600 hover:text-red-800 p-1"
                                style="display: none;">
                            <g:render template="/components/icon" model="[name: 'delete', size: 'sm']"/>
                        </button>
                    </div>
                    
                    <div class="grid md:grid-cols-3 gap-3">
                        <!-- First Name -->
                        <div>
                            <label class="block text-sm font-medium text-gray-700 mb-1">First Name *</label>
                            <input type="text" 
                                   name="students[0].firstName" 
                                   required
                                   placeholder="Enter first name"
                                   class="w-full px-3 py-2 border border-gray-300 rounded-lg focus:ring-2 focus:ring-green-500 focus:border-transparent text-sm">
                        </div>

                        <!-- Last Name -->
                        <div>
                            <label class="block text-sm font-medium text-gray-700 mb-1">Last Name *</label>
                            <input type="text" 
                                   name="students[0].lastName" 
                                   required
                                   placeholder="Enter last name"
                                   class="w-full px-3 py-2 border border-gray-300 rounded-lg focus:ring-2 focus:ring-green-500 focus:border-transparent text-sm">
                        </div>

                        <!-- Date of Birth -->
                        <div>
                            <label class="block text-sm font-medium text-gray-700 mb-1">Date of Birth *</label>
                            <input type="date" 
                                   name="students[0].dateOfBirth" 
                                   required
                                   class="w-full px-3 py-2 border border-gray-300 rounded-lg focus:ring-2 focus:ring-green-500 focus:border-transparent text-sm">
                        </div>
                    </div>
                </div>
            </div>
        </div>

        <!-- Form Actions -->
        <div class="flex items-center justify-between pt-4 border-t border-gray-200">
            <div class="text-sm text-gray-600">
                * Required fields
            </div>
            
            <div class="flex items-center space-x-3">
                <button type="button"
                        hx-get="/universal/showView"
                        hx-vals='{"template": "students/students", "data[clubs]": "list:Club", "data[studentCount]": "count:Student"}'
                        hx-target="#main-content-area"
                        hx-swap="innerHTML"
                        class="px-6 py-3 text-sm font-medium text-gray-700 bg-gray-100 hover:bg-gray-200 rounded-lg transition-colors">
                    Cancel
                </button>
                
<g:render template="/components/submitButton" model="[
                    text: 'Create Household',
                    icon: 'check',
                    color: 'green',
                    indicatorId: 'save-indicator'
                ]"/>
            </div>
        </div>
    </form>
</div>

<script>
(function() {
    let childIndex = 1;

    window.addChildForm = function() {
    const container = document.getElementById('children-container');
    const newChildForm = document.createElement('div');
    newChildForm.className = 'child-form bg-white rounded-lg p-4 mb-4 border border-blue-200';
    newChildForm.setAttribute('data-child-index', childIndex);
    
    newChildForm.innerHTML = 
        '<div class="flex items-center justify-between mb-3">' +
            '<h4 class="font-medium text-gray-900">Child #' + (childIndex + 1) + '</h4>' +
            '<button type="button" onclick="removeChildForm(this)" class="text-red-600 hover:text-red-800 p-1">' +
                '<svg class="w-4 h-4" fill="none" stroke="currentColor" viewBox="0 0 24 24">' +
                    '<path stroke-linecap="round" stroke-linejoin="round" stroke-width="2" d="M19 7l-.867 12.142A2 2 0 0116.138 21H7.862a2 2 0 01-1.995-1.858L5 7m5 4v6m4-6v6m1-10V4a1 1 0 00-1-1h-4a1 1 0 00-1 1v3M4 7h16"/>' +
                '</svg>' +
            '</button>' +
        '</div>' +
        '<div class="grid md:grid-cols-3 gap-3">' +
            '<div>' +
                '<label class="block text-sm font-medium text-gray-700 mb-1">First Name *</label>' +
                '<input type="text" name="students[' + childIndex + '].firstName" required placeholder="Enter first name" class="w-full px-3 py-2 border border-gray-300 rounded-lg focus:ring-2 focus:ring-green-500 focus:border-transparent text-sm">' +
            '</div>' +
            '<div>' +
                '<label class="block text-sm font-medium text-gray-700 mb-1">Last Name *</label>' +
                '<input type="text" name="students[' + childIndex + '].lastName" required placeholder="Enter last name" class="w-full px-3 py-2 border border-gray-300 rounded-lg focus:ring-2 focus:ring-green-500 focus:border-transparent text-sm">' +
            '</div>' +
            '<div>' +
                '<label class="block text-sm font-medium text-gray-700 mb-1">Date of Birth *</label>' +
                '<input type="date" name="students[' + childIndex + '].dateOfBirth" required class="w-full px-3 py-2 border border-gray-300 rounded-lg focus:ring-2 focus:ring-green-500 focus:border-transparent text-sm">' +
            '</div>' +
        '</div>';
    
    container.appendChild(newChildForm);
    childIndex++;
    updateRemoveButtons();
    };

    window.removeChildForm = function(button) {
    const childForm = button.closest('.child-form');
    childForm.remove();
    updateChildNumbers();
    updateRemoveButtons();
    };

    function updateChildNumbers() {
    const childForms = document.querySelectorAll('.child-form');
    childForms.forEach((form, index) => {
        const header = form.querySelector('h4');
        header.textContent = 'Child #' + (index + 1);
    });
    }

    function updateRemoveButtons() {
    const childForms = document.querySelectorAll('.child-form');
    const removeButtons = document.querySelectorAll('.child-form button[onclick="removeChildForm(this)"]');
    
    removeButtons.forEach(button => {
        button.style.display = childForms.length > 1 ? 'block' : 'none';
    });
    }
})();
</script>