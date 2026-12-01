// Centralized DOM references for all views.
// Keeping selectors in one module makes the rest of the frontend easier to read and update.

// Session bar (shown once logged in)
export const sessionBarEl = document.getElementById("session-bar");
export const sessionUsernameEl = document.getElementById("session-username");
export const homeButtonEl = document.getElementById("home-button");
export const progressButtonEl = document.getElementById("progress-button");
export const analyticsButtonEl = document.getElementById("analytics-button");
export const logoutButtonEl = document.getElementById("logout-button");

// Login / signup
export const authViewEl = document.getElementById("auth-view");
export const authTitleEl = document.getElementById("auth-title");
export const authFormEl = document.getElementById("auth-form");
export const authUsernameInputEl = document.getElementById("auth-username-input");
export const authUsernameHintEl = document.getElementById("auth-username-hint");
export const authUsernameErrorEl = document.getElementById("auth-username-error");
export const authPasswordInputEl = document.getElementById("auth-password-input");
export const authPasswordHintEl = document.getElementById("auth-password-hint");
export const authPasswordErrorEl = document.getElementById("auth-password-error");
export const authRememberLabelEl = document.getElementById("auth-remember-label");
export const authRememberCheckboxEl = document.getElementById("auth-remember-checkbox");
export const authFormErrorEl = document.getElementById("auth-form-error");
export const authSubmitButtonEl = document.getElementById("auth-submit-button");
export const authSwitchTextEl = document.getElementById("auth-switch-text");
export const authSwitchButtonEl = document.getElementById("auth-switch-button");

export const welcomeViewEl = document.getElementById("welcome-view");
export const deckSelectionViewEl = document.getElementById("deck-selection-view");
export const studyViewEl = document.getElementById("study-view");
export const editDeckSelectionViewEl = document.getElementById("edit-deck-selection-view");
export const createDeckViewEl = document.getElementById("create-deck-view");
export const editViewEl = document.getElementById("edit-view");

export const studyModeButtonEl = document.getElementById("study-mode-button");
export const editModeButtonEl = document.getElementById("edit-mode-button");
export const backToHomeButtonEl = document.getElementById("back-to-home-button");
export const backToDecksButtonEl = document.getElementById("back-to-decks-button");

export const deckListEl = document.getElementById("deck-list");
export const deckListStatusEl = document.getElementById("deck-list-status");

// Generate a starter deck (Study Mode's deck list)
export const generateDeckRowEl = document.getElementById("generate-deck-row");
export const generateTopicSelectEl = document.getElementById("generate-topic-select");
export const generateDeckButtonEl = document.getElementById("generate-deck-button");
export const generateDeckStatusEl = document.getElementById("generate-deck-status");

export const deckTitleEl = document.getElementById("deck-title");
export const cardPositionEl = document.getElementById("card-position");
export const flashcardEl = document.getElementById("flashcard");
export const cardFaceLabelEl = document.getElementById("card-face-label");
export const cardTextEl = document.getElementById("card-text");
export const studyEmptyStateEl = document.getElementById("study-empty-state");
export const studyEmptyStateHeadingEl = studyEmptyStateEl.querySelector("h3");
export const studyEmptyStateTextEl = studyEmptyStateEl.querySelector("p");
export const prevButtonEl = document.getElementById("prev-button");
export const nextButtonEl = document.getElementById("next-button");
export const markForReviewCheckboxEl = document.getElementById("mark-for-review-checkbox");
export const saveStatusEl = document.getElementById("save-status");

// Edit deck selection
export const editBackToHomeButtonEl = document.getElementById("edit-back-to-home-button");
export const addDeckButtonEl = document.getElementById("add-deck-button");
export const editDeckListEl = document.getElementById("edit-deck-list");
export const editDeckListStatusEl = document.getElementById("edit-deck-list-status");

// Create deck
export const createDeckBackButtonEl = document.getElementById("create-deck-back-button");
export const createDeckNameInputEl = document.getElementById("create-deck-name-input");
export const createDeckDescriptionInputEl = document.getElementById("create-deck-description-input");
export const createDeckSubmitButtonEl = document.getElementById("create-deck-submit-button");
export const createDeckStatusEl = document.getElementById("create-deck-status");

// Edit view
export const editDeckNameInputEl = document.getElementById("edit-deck-name-input");
export const editDeckDescriptionInputEl = document.getElementById("edit-deck-description-input");
export const saveDeckButtonEl = document.getElementById("save-deck-button");
export const deleteDeckButtonEl = document.getElementById("delete-deck-button");
export const backToEditDecksButtonEl = document.getElementById("back-to-edit-decks-button");
export const editStatusEl = document.getElementById("edit-status");
export const addCardButtonEl = document.getElementById("add-card-button");
export const cardSidebarListEl = document.getElementById("card-sidebar-list");
export const cardEditorEmptyStateEl = document.getElementById("card-editor-empty-state");
export const cardEditorFormEl = document.getElementById("card-editor-form");
export const editCardFrontEl = document.getElementById("edit-card-front");
export const editCardBackEl = document.getElementById("edit-card-back");
export const saveCardButtonEl = document.getElementById("save-card-button");
export const deleteCardButtonEl = document.getElementById("delete-card-button");

// Progress
export const progressViewEl = document.getElementById("progress-view");
export const progressBackButtonEl = document.getElementById("progress-back-button");
export const progressTableEl = document.getElementById("progress-table");
export const progressTableBodyEl = document.getElementById("progress-table-body");
export const progressStatusEl = document.getElementById("progress-status");
export const progressAnalyticsLineEl = document.getElementById("progress-analytics-line");
export const progressAnalyticsTextEl = document.getElementById("progress-analytics-text");
export const progressAnalyticsLinkEl = document.getElementById("progress-analytics-link");

// Analytics
export const analyticsViewEl = document.getElementById("analytics-view");
export const analyticsBackButtonEl = document.getElementById("analytics-back-button");
export const analyticsContentEl = document.getElementById("analytics-content");
export const analyticsTotalReviewedEl = document.getElementById("analytics-total-reviewed");
export const analyticsFlagRateEl = document.getElementById("analytics-flag-rate");
export const analyticsStudySavesEl = document.getElementById("analytics-study-saves");
export const analyticsWeekTotalEl = document.getElementById("analytics-week-total");
export const analyticsDaysChartEl = document.getElementById("analytics-days-chart");
export const analyticsBusiestEl = document.getElementById("analytics-busiest");
export const analyticsHoursChartEl = document.getElementById("analytics-hours-chart");
export const analyticsStatusEl = document.getElementById("analytics-status");
