<%--
Club Books Management Template
Loaded via: /universal/showView with template=clubs/clubBooks, data[club]=get:Club:clubId, data[allBooks]=list:Book
--%>

<div class="min-h-screen bg-gray-50 pb-20">
    <!-- Header -->
    <div class="bg-gradient-to-r from-purple-600 to-blue-600 text-white px-4 py-6">
        <div class="max-w-4xl mx-auto">
            <h1 class="text-2xl font-bold mb-2">Manage Books - ${club?.name}</h1>
            <div class="text-purple-100">
                ${club?.ageRange} • Assign or create books for this club
            </div>
        </div>
    </div>

    <div class="max-w-4xl mx-auto px-4 py-6 space-y-6">
        
        <!-- Back Button -->
        <div class="bg-white rounded-xl shadow-lg p-4">
            <button hx-get="/universal/showView"
                    hx-vals='{"template": "clubs/clubs", "data[clubs]": "list:Club", "data[clubCount]": "count:Club"}'
                    hx-target="#clubs-page-content"
                    hx-swap="innerHTML"
                    class="flex items-center space-x-2 text-purple-600 hover:text-purple-800 font-medium">
                <svg class="w-5 h-5" fill="none" stroke="currentColor" viewBox="0 0 24 24">
                    <path stroke-linecap="round" stroke-linejoin="round" stroke-width="2" d="M10 19l-7-7m0 0l7-7m0 7h18"/>
                </svg>
                <span>Back to Club Management</span>
            </button>
        </div>

        <!-- Book Management Content -->
        <div class="bg-white rounded-xl shadow-lg p-6">

    <div class="grid md:grid-cols-2 gap-6">
        <!-- Current Books -->
        <div>
            <h3 class="font-semibold text-gray-900 mb-4">Assigned Books (${club?.books?.size() ?: 0})</h3>
            <div class="space-y-2 max-h-64 overflow-y-auto">
                <g:if test="${club?.books}">
                    <g:each in="${club.books}" var="book">
                        <div class="flex items-center justify-between p-3 bg-green-50 border border-green-200 rounded-lg">
                            <div>
                                <div class="font-medium text-gray-900">${book.name}</div>
                                <div class="text-sm text-gray-600">${book.chapters?.size() ?: 0} chapters</div>
                            </div>
                            <div class="flex items-center space-x-2">
                                <button hx-get="/universal/showView?bookId=${book.id}&clubId=${club.id}"
                                        hx-vals='{"template": "books/createBook", "data[book]": "get:Book:bookId", "data[club]": "get:Club:clubId", "data[editMode]": "literal:true"}'
                                        hx-target="#clubs-page-content"
                                        hx-swap="innerHTML"
                                        class="text-blue-600 hover:text-blue-700 p-1"
                                        title="Edit Book">
                                    <svg class="w-4 h-4" fill="none" stroke="currentColor" viewBox="0 0 24 24">
                                        <path stroke-linecap="round" stroke-linejoin="round" stroke-width="2" d="M11 5H6a2 2 0 00-2 2v11a2 2 0 002 2h11a2 2 0 002-2v-5m-1.414-9.414a2 2 0 112.828 2.828L11.828 15H9v-2.828l8.586-8.586z"/>
                                    </svg>
                                </button>
                                <button hx-put="/api/universal/Book/${book.id}?domainName=Book&refreshClubId=${club.id}&club.id="
                                        hx-vals='{"template": "clubs/clubBooks", "data[club]": "get:Club:refreshClubId", "data[allBooks]": "list:Book"}'
                                        hx-target="#clubs-page-content"
                                        hx-swap="innerHTML"
                                        class="text-red-600 hover:text-red-700 text-sm">
                                    Remove
                                </button>
                            </div>
                        </div>
                    </g:each>
                </g:if>
                <g:else>
                    <div class="text-center py-8 text-gray-500">
                        No books assigned to this club yet
                    </div>
                </g:else>
            </div>
        </div>

        <!-- Available Books -->
        <div>
            <h3 class="font-semibold text-gray-900 mb-4">Available Books</h3>
            <div class="space-y-2 max-h-64 overflow-y-auto">
                <g:each in="${allBooks?.findAll { !club?.books?.contains(it) }}" var="book">
                    <div class="flex items-center justify-between p-3 bg-gray-50 border border-gray-200 rounded-lg">
                        <div>
                            <div class="font-medium text-gray-900">${book.name}</div>
                            <div class="text-sm text-gray-600">
                                ${book.chapters?.size() ?: 0} chapters
                            </div>
                        </div>
                        <div class="flex items-center space-x-2">
                            <button hx-get="/universal/showView?bookId=${book.id}&clubId=${club.id}"
                                    hx-vals='{"template": "books/createBook", "data[book]": "get:Book:bookId", "data[club]": "get:Club:clubId", "data[editMode]": "literal:true"}'
                                    hx-target="#clubs-page-content"
                                    hx-swap="innerHTML"
                                    class="text-gray-600 hover:text-gray-700 p-1"
                                    title="Edit Book">
                                <svg class="w-4 h-4" fill="none" stroke="currentColor" viewBox="0 0 24 24">
                                    <path stroke-linecap="round" stroke-linejoin="round" stroke-width="2" d="M11 5H6a2 2 0 00-2 2v11a2 2 0 002 2h11a2 2 0 002-2v-5m-1.414-9.414a2 2 0 112.828 2.828L11.828 15H9v-2.828l8.586-8.586z"/>
                                </svg>
                            </button>
                            <button type="button"
                                    hx-put="/api/universal/Book/${book.id}?domainName=Book&refreshClubId=${club.id}&club.id=${club.id}"
                                    hx-vals='{"template": "clubs/clubBooks", "data[club]": "get:Club:refreshClubId", "data[allBooks]": "list:Book"}'
                                    hx-target="#clubs-page-content"
                                    hx-swap="innerHTML"
                                    class="text-blue-600 hover:text-blue-700 text-sm">
                                Add
                            </button>
                        </div>
                    </div>
                </g:each>
            </div>
        </div>
    </div>

    <!-- Create New Book -->
    <div class="mt-6 pt-6 border-t border-gray-200">
        <h3 class="font-semibold text-gray-900 mb-4">Create New Book</h3>
        <div class="bg-gray-50 rounded-lg p-4">
            <p class="text-sm text-gray-600 mb-3">Create a complete Awana handbook with chapters and sections</p>
            <button hx-get="/universal/showView?clubId=${club.id}"
                    hx-vals='{"template": "books/createBook", "data[club]": "get:Club:clubId"}'
                    hx-target="#clubs-page-content"
                    hx-swap="innerHTML"
                    class="w-full bg-green-600 hover:bg-green-700 text-white px-4 py-3 rounded-lg font-medium transition-colors flex items-center justify-center space-x-2">
                <svg class="w-5 h-5" fill="none" stroke="currentColor" viewBox="0 0 24 24">
                    <path stroke-linecap="round" stroke-linejoin="round" stroke-width="2" d="M12 6.253v13m0-13C10.832 5.477 9.246 5 7.5 5S4.168 5.477 3 6.253v13C4.168 18.477 5.754 18 7.5 18s3.332.477 4.5 1.253m0-13C13.168 5.477 14.754 5 16.5 5c1.746 0 3.332.477 4.5 1.253v13C19.832 18.477 18.246 18 16.5 18c-1.746 0-3.332.477-4.5 1.253"/>
                </svg>
                <span>Create Book with Chapters</span>
            </button>
        </div>
    </div>
        
        </div>
    </div>
</div>