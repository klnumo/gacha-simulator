const API_URL = ['localhost', '127.0.0.1'].includes(window.location.hostname)
    ? 'http://localhost:8080/api'
    : `${window.location.origin}/api`;
// Версия приложения для сброса кэша
const APP_VERSION = '1.2';

// Принудительная очистка старых данных при обновлении версии
if (localStorage.getItem('gachaAppVersion') !== APP_VERSION) {
    console.log('Updating app version, clearing local storage...');
    localStorage.clear();
    localStorage.setItem('gachaAppVersion', APP_VERSION);
}

let currentUserId = null;
let currentPityCounter = 0;
let currentCurrency = 0;
let flappyGame = null;

// Маппинг типов предметов на emoji
const ITEM_ICONS = {
    'WEAPON': '⚔️',
    'CHARACTER': '👤',
    'ARTIFACT': '💎',
    'ARMOR': '🛡️',
    'CONSUMABLE': '🍖'
};

// Инициализация при загрузке страницы
document.addEventListener('DOMContentLoaded', () => {
    checkExistingUser();
    setupEventListeners();
    
    // Init game
    flappyGame = new FlappyGame('flappy-canvas', handleGameOver);
});

function showApp() {
    document.getElementById('intro-page').classList.add('hidden');
    document.getElementById('app-container').classList.remove('hidden');
    document.getElementById('loginModal').classList.add('hidden');
}

function showIntro() {
    document.getElementById('intro-page').classList.remove('hidden');
    document.getElementById('app-container').classList.add('hidden');
    document.getElementById('loginModal').classList.add('hidden');
}

window.showAuthModal = function(mode) {
    const modal = document.getElementById('loginModal');
    const registerForm = document.getElementById('registerForm');
    const loginForm = document.getElementById('loginForm');
    const modalTitle = document.getElementById('modalTitle');
    const toggleBtn = document.getElementById('toggleAuthBtn');
    
    modal.classList.remove('hidden');
    
    if (mode === 'login') {
        registerForm.classList.add('hidden');
        loginForm.classList.remove('hidden');
        modalTitle.textContent = 'Вход';
        toggleBtn.textContent = 'Создать аккаунт';
    } else {
        registerForm.classList.remove('hidden');
        loginForm.classList.add('hidden');
        modalTitle.textContent = 'Регистрация';
        toggleBtn.textContent = 'У меня уже есть аккаунт';
    }
}

window.closeAuthModal = function() {
    document.getElementById('loginModal').classList.add('hidden');
}

function setupEventListeners() {
    // Auth
    document.getElementById('registerForm').addEventListener('submit', handleRegister);
    document.getElementById('loginForm').addEventListener('submit', handleLogin);
    document.getElementById('verifyForm').addEventListener('submit', handleVerify);
    document.getElementById('toggleAuthBtn').addEventListener('click', toggleAuthMode);
    
    // Navigation
    document.querySelectorAll('.nav-tab').forEach(tab => {
        tab.addEventListener('click', () => switchTab(tab.dataset.tab));
    });
    
    // Gacha
    document.getElementById('singlePull').addEventListener('click', () => performPull(1));
    document.getElementById('tenPull').addEventListener('click', () => performPull(10));
    document.getElementById('closeResults').addEventListener('click', closeResults);
    document.getElementById('addCurrencyBtn').addEventListener('click', addCurrency);
    document.getElementById('logoutBtn').addEventListener('click', handleLogout);
    
    // Game
    document.getElementById('start-game-btn').addEventListener('click', startGame);
    
    // Admin
    document.getElementById('refreshUsersBtn').addEventListener('click', loadAllUsers);
    document.getElementById('adminAddCurrencyBtn').addEventListener('click', () => adminModifyCurrency('add'));
    document.getElementById('adminSetCurrencyBtn').addEventListener('click', () => adminModifyCurrency('set'));
    document.getElementById('adminAddItemBtn').addEventListener('click', adminAddItem);
    document.getElementById('adminResetUserBtn').addEventListener('click', adminResetUser);
    document.getElementById('adminClearLeaderboardBtn').addEventListener('click', adminClearLeaderboard);
    
    // Collection filters
    document.querySelectorAll('.filter-btn').forEach(btn => {
        btn.addEventListener('click', () => filterCollection(btn.dataset.rarity));
    });
}

function checkExistingUser() {
    const savedUserId = localStorage.getItem('gachaUserId');
    if (savedUserId) {
        currentUserId = parseInt(savedUserId);
        showApp();
        loadUserData();
    } else {
        showIntro();
    }
}

async function handleRegister(e) {
    e.preventDefault();
    const username = document.getElementById('regUsername').value;
    const email = document.getElementById('regEmail').value;
    const password = document.getElementById('regPassword').value;
    
    try {
        const response = await fetch(`${API_URL}/users/create`, {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify({ username, email, password })
        });
        
        if (response.status === 202) {
            // Verification required
            document.getElementById('registerForm').classList.add('hidden');
            document.getElementById('verifyForm').classList.remove('hidden');
            document.getElementById('verifyEmail').value = email;
            document.getElementById('modalTitle').textContent = 'Подтверждение Email';
            document.getElementById('toggleAuthBtn').style.display = 'none';
            document.querySelector('.or-divider').style.display = 'none';
            showToast('Код отправлен! Проверьте консоль сервера.', 'info');
            return;
        }

        if (!response.ok) throw new Error('Registration failed');
        
        const data = await response.json();
        loginUser(data);
        showToast('Регистрация успешна!', 'success');
    } catch (error) {
        showToast('Ошибка регистрации. Возможно, пользователь уже существует.', 'error');
    }
}

async function handleVerify(e) {
    e.preventDefault();
    const email = document.getElementById('verifyEmail').value;
    const code = document.getElementById('verifyCode').value;

    try {
        const response = await fetch(`${API_URL}/users/verify`, {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify({ email, code })
        });

        if (!response.ok) throw new Error('Verification failed');

        const data = await response.json();
        loginUser(data);
        showToast('Email подтвержден! Вход выполнен.', 'success');
    } catch (error) {
        showToast('Неверный код подтверждения', 'error');
    }
}

async function handleLogin(e) {
    e.preventDefault();
    const username = document.getElementById('loginUsername').value;
    const password = document.getElementById('loginPassword').value;
    
    try {
        const response = await fetch(`${API_URL}/users/login`, {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify({ username, password })
        });
        
        if (!response.ok) throw new Error('Login failed');
        
        const data = await response.json();
        loginUser(data);
        showToast('Вход выполнен!', 'success');
    } catch (error) {
        showToast('Неверное имя пользователя или пароль', 'error');
    }
}

function loginUser(userData) {
    currentUserId = userData.id;
    localStorage.setItem('gachaUserId', currentUserId);
    if (userData.token) {
        localStorage.setItem('gachaToken', userData.token);
    }
    showApp();
    loadUserData();
}

function getAuthHeaders() {
    const token = localStorage.getItem('gachaToken');
    return {
        'Content-Type': 'application/json',
        'Authorization': `Bearer ${token}`
    };
}

function toggleAuthMode() {
    const registerForm = document.getElementById('registerForm');
    const loginForm = document.getElementById('loginForm');
    const verifyForm = document.getElementById('verifyForm');
    const modalTitle = document.getElementById('modalTitle');
    const toggleBtn = document.getElementById('toggleAuthBtn');
    const divider = document.querySelector('.or-divider');
    
    // Reset verify state if needed
    verifyForm.classList.add('hidden');
    toggleBtn.style.display = 'block';
    divider.style.display = 'block';

    if (registerForm.classList.contains('hidden') && loginForm.classList.contains('hidden')) {
        // If we were in verify mode, go to login
        registerForm.classList.add('hidden');
        loginForm.classList.remove('hidden');
        modalTitle.textContent = 'Вход';
        toggleBtn.textContent = 'Создать аккаунт';
    } else if (registerForm.classList.contains('hidden')) {
        // Switch to Register
        registerForm.classList.remove('hidden');
        loginForm.classList.add('hidden');
        modalTitle.textContent = 'Регистрация';
        toggleBtn.textContent = 'У меня уже есть аккаунт';
    } else {
        // Switch to Login
        registerForm.classList.add('hidden');
        loginForm.classList.remove('hidden');
        modalTitle.textContent = 'Вход';
        toggleBtn.textContent = 'Создать аккаунт';
    }
}

async function loadUserData() {
    if (!currentUserId || currentUserId === 'undefined') {
        handleSessionExpired();
        return;
    }

    try {
        const response = await fetch(`${API_URL}/users/${currentUserId}`);
        
        if (!response.ok) {
            if (response.status === 404 || response.status === 405) {
                handleSessionExpired();
                return;
            }
            throw new Error('Failed to load user data');
        }

        const data = await response.json();
        
        document.getElementById('username').textContent = data.username;
        document.getElementById('currencyAmount').textContent = data.currency;
        
        // Level Info
        document.getElementById('userLevel').textContent = `Lvl ${data.level}`;
        document.getElementById('userXp').textContent = `(${data.xp}/${data.nextLevelXp})`;
        
        currentCurrency = data.currency;
        
        // Role handling
        const roleBadge = document.getElementById('roleBadge');
        const addCurrencyBtn = document.getElementById('addCurrencyBtn');
        
        if (data.role === 'ADMIN') {
            roleBadge.classList.remove('hidden');
            addCurrencyBtn.style.display = 'inline-block';
            document.getElementById('adminTabBtn').classList.remove('hidden');
        } else {
            roleBadge.classList.add('hidden');
            addCurrencyBtn.style.display = 'none';
            document.getElementById('adminTabBtn').classList.add('hidden');
        }
        
        updatePullButtons();
        loadCollection();
        loadStats();
    } catch (error) {
        console.error('Error loading user data:', error);
    }
}

function handleSessionExpired() {
    localStorage.removeItem('gachaUserId');
    localStorage.removeItem('gachaToken');
    currentUserId = null;
    showIntro();
    showToast('Сессия истекла. Пожалуйста, войдите снова.', 'info');
}

function updatePullButtons() {
    const singleBtn = document.getElementById('singlePull');
    const tenBtn = document.getElementById('tenPull');
    
    singleBtn.disabled = currentCurrency < 160;
    tenBtn.disabled = currentCurrency < 1600;
}

// Game Logic
function startGame() {
    document.getElementById('game-overlay').classList.add('hidden');
    flappyGame.start();
}

async function handleGameOver(score) {
    document.getElementById('game-overlay').classList.remove('hidden');
    document.getElementById('game-message').innerHTML = `Игра окончена!<br>Счет: ${score}`;
    document.getElementById('start-game-btn').textContent = 'Играть снова';
    
    if (score > 0) {
        try {
            const response = await fetch(`${API_URL}/games/flappy/reward`, {
                method: 'POST',
                headers: getAuthHeaders(),
                body: JSON.stringify({ score: score })
            });
            
            if (response.ok) {
                const data = await response.json();
                currentCurrency = data.currency;
                document.getElementById('currencyAmount').textContent = currentCurrency;
                updatePullButtons();
                
                let msg = `Получено ${data.reward} алмазов и ${data.xp} XP!`;
                if (data.leveledUp) msg += " LEVEL UP!";
                showToast(msg, 'success');
                
                // Update UI
                loadUserData();
                loadLeaderboard('flappy');
            }
        } catch (error) {
            console.error('Error claiming reward:', error);
        }
    }
}

async function performPull(count) {
    const cost = count === 1 ? 160 : 1600;
    if (currentCurrency < cost) {
        showToast('Недостаточно валюты!', 'error');
        return;
    }
    
    try {
        const response = await fetch(`${API_URL}/gacha/pull`, {
            method: 'POST',
            headers: getAuthHeaders(),
            body: JSON.stringify({
                userId: currentUserId,
                count: count,
                bannerType: 'standard'
            })
        });
        
        const data = await response.json();
        
        currentCurrency = data.remainingCurrency;
        currentPityCounter = data.currentPityCounter;
        
        // Update Level Info
        if (data.level) {
            document.getElementById('userLevel').textContent = `Lvl ${data.level}`;
            document.getElementById('userXp').textContent = `(${data.xp}/${data.level * 1000})`;
        }

        if (data.leveledUp) {
            showToast('🎉 LEVEL UP! Вы достигли уровня ' + data.level, 'success');
        }

        document.getElementById('currencyAmount').textContent = currentCurrency;
        updatePityDisplay();
        updatePullButtons();
        
        showPullResults(data.results);
        
        // Проверка на legendary
        const hasLegendary = data.results.some(r => r.item.rarity === 'LEGENDARY');
        if (hasLegendary) {
            showToast('🎉 LEGENDARY!!! Поздравляем!', 'success');
        }
        
    } catch (error) {
        showToast('Ошибка при выполнении pull', 'error');
    }
}

function showPullResults(results) {
    const resultsContainer = document.getElementById('pullResults');
    const resultsGrid = document.getElementById('resultsGrid');
    
    resultsGrid.innerHTML = '';
    
    results.forEach((result, index) => {
        setTimeout(() => {
            const card = createResultCard(result);
            resultsGrid.appendChild(card);
        }, index * 100);
    });
    
    resultsContainer.classList.remove('hidden');
}

function createResultCard(result) {
    const card = document.createElement('div');
    const rarity = result.item.rarity.toLowerCase();
    card.className = `result-card ${rarity}`;
    
    const icon = ITEM_ICONS[result.item.itemType] || '❓';
    
    card.innerHTML = `
        <div class="rarity-badge ${rarity}">${result.item.rarity}</div>
        <div class="item-icon">${icon}</div>
        <div class="item-name">${result.item.name}</div>
        <div class="item-type">${result.item.itemType}</div>
        ${result.isNew ? '<span class="new-badge">NEW!</span>' : ''}
    `;
    
    return card;
}

function closeResults() {
    document.getElementById('pullResults').classList.add('hidden');
    loadCollection();
    loadStats();
}

function updatePityDisplay() {
    document.getElementById('pityCount').textContent = currentPityCounter;
    const progress = (currentPityCounter / 90) * 100;
    document.getElementById('pityProgress').style.width = progress + '%';
}

function switchTab(tabName) {
    document.querySelectorAll('.nav-tab').forEach(tab => tab.classList.remove('active'));
    document.querySelectorAll('.tab-content').forEach(content => content.classList.remove('active'));
    
    document.querySelector(`[data-tab="${tabName}"]`).classList.add('active');
    document.getElementById(`${tabName}-tab`).classList.add('active');
    
    // Stop game if switching away
    if (tabName !== 'flappy' && flappyGame) {
        flappyGame.stop();
        document.getElementById('game-overlay').classList.remove('hidden');
        document.getElementById('game-message').textContent = 'Пауза';
        document.getElementById('start-game-btn').textContent = 'Продолжить';
    }
    
    if (tabName === 'collection') {
        loadCollection();
    } else if (tabName === 'stats') {
        loadStats();
    } else if (tabName === 'admin') {
        loadAllUsers();
    } else if (tabName === 'flappy') {
        loadLeaderboard('flappy');
    } else if (tabName === 'snake') {
        loadLeaderboard('snake');
    } else if (tabName === 'leaderboard') {
        loadLeaderboard('level');
    }
}

async function loadCollection() {
    if (!currentUserId) return;
    
    try {
        const response = await fetch(`${API_URL}/collection/${currentUserId}`);
        
        if (!response.ok) {
            if (response.status === 404 || response.status === 405) {
                handleSessionExpired();
                return;
            }
            throw new Error('Failed to load collection');
        }

        const data = await response.json();
        
        const grid = document.getElementById('collectionGrid');
        grid.innerHTML = '';
        
        if (data.items.length === 0) {
            grid.innerHTML = '<p class="loading">Ваша коллекция пуста. Сделайте pull!</p>';
            return;
        }
        
        data.items.forEach(item => {
            const card = createCollectionCard(item);
            grid.appendChild(card);
        });
        
        window.collectionData = data.items; // Сохраняем для фильтрации
    } catch (error) {
        console.error('Error loading collection:', error);
        document.getElementById('collectionGrid').innerHTML = '<p class="error">Ошибка загрузки коллекции</p>';
    }
}

function createCollectionCard(collectionItem) {
    const card = document.createElement('div');
    const rarity = collectionItem.item.rarity.toLowerCase();
    card.className = `collection-card ${rarity}`;
    card.dataset.rarity = collectionItem.item.rarity;
    
    const icon = ITEM_ICONS[collectionItem.item.itemType] || '❓';
    
    card.innerHTML = `
        <div class="quantity">x${collectionItem.quantity}</div>
        <div class="item-icon">${icon}</div>
        <div class="item-name">${collectionItem.item.name}</div>
        <div class="item-type">${collectionItem.item.itemType}</div>
        <div class="rarity-badge ${rarity}">${collectionItem.item.rarity}</div>
    `;
    
    return card;
}

function filterCollection(rarity) {
    document.querySelectorAll('.filter-btn').forEach(btn => btn.classList.remove('active'));
    event.target.classList.add('active');
    
    const cards = document.querySelectorAll('.collection-card');
    
    cards.forEach(card => {
        if (rarity === 'all' || card.dataset.rarity === rarity) {
            card.style.display = 'block';
        } else {
            card.style.display = 'none';
        }
    });
}

async function loadStats() {
    if (!currentUserId) return;

    try {
        const response = await fetch(`${API_URL}/stats/${currentUserId}`);
        
        if (!response.ok) {
            if (response.status === 404 || response.status === 405) {
                handleSessionExpired();
                return;
            }
            throw new Error('Failed to load stats');
        }

        const data = await response.json();
        
        document.getElementById('totalPulls').textContent = data.stats.totalPulls;
        document.getElementById('legendaryCount').textContent = data.stats.legendaryCount;
        document.getElementById('epicCount').textContent = data.stats.epicCount;
        document.getElementById('rareCount').textContent = data.stats.rareCount;
        document.getElementById('commonCount').textContent = data.stats.commonCount;
        document.getElementById('uniqueItems').textContent = data.stats.uniqueItems;
        document.getElementById('avgPulls').textContent = data.stats.averagePullsPerLegendary.toFixed(1);
        
        const historyList = document.getElementById('historyList');
        historyList.innerHTML = '';
        
        if (data.recentPulls.length === 0) {
            historyList.innerHTML = '<p class="loading">История пуста</p>';
            return;
        }
        
        data.recentPulls.forEach(pull => {
            const item = document.createElement('div');
            item.className = `history-item ${pull.rarity.toLowerCase()}`;
            
            const date = new Date(pull.pulledAt).toLocaleString('ru-RU');
            
            item.innerHTML = `
                <div>
                    <strong>Item ID: ${pull.itemId}</strong>
                    <div style="color: var(--text-secondary); font-size: 0.9em;">${date}</div>
                </div>
                <div>
                    <span class="rarity-badge ${pull.rarity.toLowerCase()}">${pull.rarity}</span>
                </div>
            `;
            
            historyList.appendChild(item);
        });
        
    } catch (error) {
        console.error('Error loading stats:', error);
        document.getElementById('historyList').innerHTML = '<p class="error">Ошибка загрузки статистики</p>';
    }
}

async function loadLeaderboard(gameType) {
    try {
        const response = await fetch(`${API_URL}/games/leaderboard/${gameType}`);
        if (!response.ok) throw new Error('Failed to load leaderboard');
        
        const data = await response.json();
        // Determine which table body to update
        let tbodyId;
        if (gameType === 'flappy') tbodyId = 'flappyLeaderboardBody';
        else if (gameType === 'snake') tbodyId = 'snakeLeaderboardBody';
        else if (gameType === 'level') tbodyId = 'levelLeaderboardBody';
        
        const tbody = document.getElementById(tbodyId);
        
        if (!tbody) return; // Safety check
        
        tbody.innerHTML = '';
        
        if (data.length === 0) {
            tbody.innerHTML = '<tr><td colspan="4" style="text-align:center;">Пока нет рекордов</td></tr>';
            return;
        }
        
        data.forEach((entry, index) => {
            const tr = document.createElement('tr');
            const date = new Date(entry.date).toLocaleDateString();
            
            // For level leaderboard, score is the level
            const scoreLabel = gameType === 'level' ? `Lvl ${entry.score}` : entry.score;
            
            tr.innerHTML = `
                <td>#${index + 1}</td>
                <td>${entry.username}</td>
                <td>${scoreLabel}</td>
                <td>${date}</td>
            `;
            tbody.appendChild(tr);
        });
    } catch (error) {
        console.error('Error loading leaderboard:', error);
    }
}

// Make it global
window.loadLeaderboard = loadLeaderboard;
window.updateUserInfo = loadUserData;

function showToast(message, type = 'info') {
    const toast = document.getElementById('toast');
    toast.textContent = message;
    toast.className = `toast ${type}`;
    toast.classList.remove('hidden');
    
    setTimeout(() => {
        toast.classList.add('hidden');
    }, 3000);
}

async function addCurrency() {
    try {
        const response = await fetch(`${API_URL}/users/${currentUserId}/currency/add`, {
            method: 'POST',
            headers: getAuthHeaders(),
            body: JSON.stringify({ amount: 1000 })
        });
        
        if (!response.ok) {
            if (response.status === 404 || response.status === 500) {
                // Если пользователь не найден (500 из-за исключения в Scala или 404)
                handleSessionExpired();
                return;
            }
            throw new Error('Failed to add currency');
        }
        
        const data = await response.json();
        currentCurrency = data.currency;
        document.getElementById('currencyAmount').textContent = currentCurrency;
        updatePullButtons();
        showToast('Получено 1000 алмазов!', 'success');
    } catch (error) {
        showToast('Ошибка добавления валюты', 'error');
    }
}

function handleLogout() {
    localStorage.removeItem('gachaUserId');
    localStorage.removeItem('gachaToken');
    currentUserId = null;
    showIntro();
}

// Admin Functions
async function loadAllUsers() {
    if (!currentUserId) return;

    try {
        const response = await fetch(`${API_URL}/admin/users`, {
            headers: {
                'Authorization': `Bearer ${localStorage.getItem('gachaToken')}`
            }
        });
        
        if (!response.ok) {
            if (response.status === 404 || response.status === 405) {
                handleSessionExpired();
                return;
            }
            throw new Error('Failed to load users');
        }
        
        const users = await response.json();
        renderUserTable(users);
    } catch (error) {
        console.error('Error loading users:', error);
        showToast('Ошибка загрузки пользователей', 'error');
    }
}

function renderUserTable(users) {
    const tbody = document.getElementById('usersTableBody');
    tbody.innerHTML = '';
    
    users.forEach(user => {
        const tr = document.createElement('tr');
        
        const isCurrentUser = user.id === currentUserId;
        const isAdmin = user.role === 'ADMIN';
        
        tr.innerHTML = `
            <td>${user.id}</td>
            <td>${user.username}</td>
            <td><span class="role-badge ${isAdmin ? 'admin' : 'user'}">${user.role}</span></td>
            <td>${user.currency} 💎</td>
            <td>
                ${!isCurrentUser ? `
                    <button class="btn-small ${isAdmin ? 'btn-danger' : 'btn-success'}" 
                            onclick="toggleUserRole(${user.id}, '${isAdmin ? 'USER' : 'ADMIN'}')">
                        ${isAdmin ? 'Снять админа' : 'Сделать админом'}
                    </button>
                    <button class="btn-small btn-secondary" onclick="openUserManagement(${user.id})">
                        Управление
                    </button>
                ` : '<span class="text-muted">Это вы</span>'}
            </td>
        `;
        tbody.appendChild(tr);
    });
}

async function toggleUserRole(targetUserId, newRole) {
    if (!confirm(`Вы уверены, что хотите изменить роль пользователя на ${newRole}?`)) return;
    
    try {
        const response = await fetch(`${API_URL}/admin/users/${targetUserId}/role`, {
            method: 'POST',
            headers: getAuthHeaders(),
            body: JSON.stringify({ role: newRole })
        });
        
        if (response.ok) {
            showToast('Роль успешно обновлена', 'success');
            loadAllUsers(); // Refresh table
        } else {
            throw new Error('Failed to update role');
        }
    } catch (error) {
        showToast('Ошибка обновления роли', 'error');
    }
}

let adminTargetUserId = null;

function openUserManagement(userId) {
    adminTargetUserId = userId;
    document.getElementById('adminTargetUserId').textContent = userId;
    document.getElementById('adminModal').classList.remove('hidden');
}

async function adminModifyCurrency(action) {
    if (!adminTargetUserId) return;
    
    const amount = parseInt(document.getElementById('adminCurrencyAmount').value);
    const endpoint = action === 'add' ? 'currency' : 'currency/set';
    
    try {
        const response = await fetch(`${API_URL}/admin/users/${adminTargetUserId}/${endpoint}`, {
            method: 'POST',
            headers: getAuthHeaders(),
            body: JSON.stringify({ amount })
        });
        
        if (response.ok) {
            showToast('Валюта обновлена', 'success');
            loadAllUsers();
        } else {
            throw new Error('Failed to update currency');
        }
    } catch (error) {
        showToast('Ошибка обновления валюты', 'error');
    }
}

async function adminAddItem() {
    if (!adminTargetUserId) return;
    
    const itemId = parseInt(document.getElementById('adminItemId').value);
    const quantity = parseInt(document.getElementById('adminItemQty').value);
    
    try {
        const response = await fetch(`${API_URL}/admin/users/${adminTargetUserId}/inventory`, {
            method: 'POST',
            headers: getAuthHeaders(),
            body: JSON.stringify({ itemId, quantity })
        });
        
        if (response.ok) {
            showToast('Предмет выдан', 'success');
        } else {
            throw new Error('Failed to add item');
        }
    } catch (error) {
        showToast('Ошибка выдачи предмета', 'error');
    }
}

async function adminResetUser() {
    if (!adminTargetUserId) return;
    if (!confirm(`ВЫ УВЕРЕНЫ? Это действие необратимо удалит весь прогресс пользователя ID ${adminTargetUserId}!`)) return;
    
    try {
        const response = await fetch(`${API_URL}/admin/users/${adminTargetUserId}/reset`, {
            method: 'POST',
            headers: getAuthHeaders()
        });
        
        if (response.ok) {
            showToast('Пользователь сброшен', 'success');
            document.getElementById('adminModal').classList.add('hidden');
            loadAllUsers();
        } else {
            throw new Error('Failed to reset user');
        }
    } catch (error) {
        showToast('Ошибка сброса пользователя', 'error');
    }
}

async function adminClearLeaderboard() {
    if (!confirm('Вы уверены, что хотите очистить ВСЮ таблицу лидеров?')) return;
    
    try {
        const response = await fetch(`${API_URL}/admin/leaderboard/clear`, {
            method: 'POST',
            headers: getAuthHeaders()
        });
        
        if (response.ok) {
            showToast('Таблица лидеров очищена', 'success');
        } else {
            throw new Error('Failed to clear leaderboard');
        }
    } catch (error) {
        showToast('Ошибка очистки таблицы', 'error');
    }
}
