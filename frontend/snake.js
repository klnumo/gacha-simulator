const canvas = document.getElementById('snakeCanvas');
const ctx = canvas.getContext('2d');
const scoreElement = document.getElementById('snakeScore');
const startBtn = document.getElementById('startSnakeBtn');

const gridSize = 20;
const tileCount = canvas.width / gridSize;

// Game State
let score = 0;
let snake = [];
let prevSnake = []; // For smooth interpolation
let food = { x: 15, y: 15 };
let velocity = { x: 0, y: 0 };
let inputQueue = []; // Buffer for rapid inputs
let isGameRunning = false;
let animationFrameId;

// Timing
let lastTime = 0;
let accumulator = 0;
const GAME_SPEED = 90; // ms per logic tick (slightly faster than 100ms for better feel)

// Assets / Styles
const colors = {
    bg: '#1a1a2e',
    grid: 'rgba(255, 255, 255, 0.05)',
    snakeHead: '#4cd137',
    snakeBody: '#44bd32',
    foodBody: '#e84118',
    foodLeaf: '#4cd137'
};

function initGame() {
    // Reset State
    snake = [
        { x: 10, y: 10 },
        { x: 10, y: 11 },
        { x: 10, y: 12 }
    ];
    prevSnake = JSON.parse(JSON.stringify(snake));
    score = 0;
    velocity = { x: 0, y: -1 }; // Start moving up
    inputQueue = [];
    
    scoreElement.textContent = score;
    createFood();
    isGameRunning = true;
    startBtn.style.display = 'none';
    
    // Reset Timing
    lastTime = performance.now();
    accumulator = 0;
    
    if (animationFrameId) cancelAnimationFrame(animationFrameId);
    requestAnimationFrame(gameLoop);
}

function gameLoop(timestamp) {
    if (!isGameRunning) return;

    const deltaTime = timestamp - lastTime;
    lastTime = timestamp;

    // Cap deltaTime to prevent spiral of death (e.g. if tab was inactive)
    if (deltaTime > 1000) {
        accumulator = 0;
    } else {
        accumulator += deltaTime;
    }

    // Fixed Time Step Update
    while (accumulator >= GAME_SPEED) {
        update();
        accumulator -= GAME_SPEED;
    }

    // Render with interpolation
    const alpha = accumulator / GAME_SPEED;
    draw(alpha);

    animationFrameId = requestAnimationFrame(gameLoop);
}

function update() {
    // Process Input
    if (inputQueue.length > 0) {
        const nextDir = inputQueue.shift();
        // Prevent 180 degree turns
        if (nextDir.x !== -velocity.x && nextDir.y !== -velocity.y) {
            velocity = nextDir;
        } else if (inputQueue.length > 0) {
            // Try next input if first was invalid
            const nextNext = inputQueue[0];
            if (nextNext.x !== -velocity.x && nextNext.y !== -velocity.y) {
                velocity = inputQueue.shift();
            }
        }
    }

    // Save state for interpolation
    prevSnake = JSON.parse(JSON.stringify(snake));

    const head = { x: snake[0].x + velocity.x, y: snake[0].y + velocity.y };

    // Wall Collision
    if (head.x < 0 || head.x >= tileCount || head.y < 0 || head.y >= tileCount) {
        gameOver();
        return;
    }

    // Self Collision
    for (let i = 0; i < snake.length; i++) {
        if (head.x === snake[i].x && head.y === snake[i].y) {
            gameOver();
            return;
        }
    }

    snake.unshift(head);

    // Food Collision
    if (head.x === food.x && head.y === food.y) {
        score++;
        scoreElement.textContent = score;
        createFood();
        // Don't pop -> snake grows
    } else {
        snake.pop();
    }
}

function draw(alpha) {
    // Clear Canvas
    ctx.fillStyle = colors.bg;
    ctx.fillRect(0, 0, canvas.width, canvas.height);

    // Draw Grid
    ctx.strokeStyle = colors.grid;
    ctx.lineWidth = 1;
    ctx.beginPath();
    for (let i = 0; i <= tileCount; i++) {
        ctx.moveTo(i * gridSize, 0);
        ctx.lineTo(i * gridSize, canvas.height);
        ctx.moveTo(0, i * gridSize);
        ctx.lineTo(canvas.width, i * gridSize);
    }
    ctx.stroke();

    // Draw Food (Apple)
    drawFood();

    // Draw Snake
    drawSnake(alpha);
}

function drawFood() {
    const cx = food.x * gridSize + gridSize / 2;
    const cy = food.y * gridSize + gridSize / 2;
    const r = gridSize / 2 - 2;

    // Apple Body
    ctx.shadowBlur = 15;
    ctx.shadowColor = colors.foodBody;
    ctx.fillStyle = colors.foodBody;
    ctx.beginPath();
    ctx.arc(cx, cy, r, 0, Math.PI * 2);
    ctx.fill();
    ctx.shadowBlur = 0;

    // Apple Leaf
    ctx.fillStyle = colors.foodLeaf;
    ctx.beginPath();
    ctx.ellipse(cx, cy - r, 4, 2, Math.PI / 4, 0, Math.PI * 2);
    ctx.fill();
    
    // Shine
    ctx.fillStyle = 'rgba(255,255,255,0.3)';
    ctx.beginPath();
    ctx.arc(cx - 2, cy - 2, r/3, 0, Math.PI * 2);
    ctx.fill();
}

function drawSnake(alpha) {
    snake.forEach((part, index) => {
        let prev = prevSnake[index];
        // If new segment (just ate), it stays in place, so prev = curr
        if (!prev) prev = part;

        // Interpolate position
        const ix = prev.x + (part.x - prev.x) * alpha;
        const iy = prev.y + (part.y - prev.y) * alpha;

        const sx = ix * gridSize;
        const sy = iy * gridSize;

        if (index === 0) {
            drawHead(sx, sy, velocity);
        } else {
            drawBodyPart(sx, sy);
        }
    });
}

function drawHead(x, y, dir) {
    ctx.fillStyle = colors.snakeHead;
    ctx.shadowBlur = 10;
    ctx.shadowColor = colors.snakeHead;
    
    // Rounded Head
    ctx.beginPath();
    ctx.roundRect(x, y, gridSize, gridSize, 6);
    ctx.fill();
    ctx.shadowBlur = 0;

    // Eyes
    ctx.fillStyle = 'white';
    const eyeSize = 3.5;
    let lx, ly, rx, ry; // Left/Right eye coords

    // Determine eye position based on direction
    if (dir.x === 1) { // Right
        lx = gridSize - 6; ly = 5;
        rx = gridSize - 6; ry = gridSize - 9;
    } else if (dir.x === -1) { // Left
        lx = 6; ly = 5;
        rx = 6; ry = gridSize - 9;
    } else if (dir.y === -1) { // Up
        lx = 5; ly = 6;
        rx = gridSize - 9; ry = 6;
    } else { // Down (or default)
        lx = 5; ly = gridSize - 6;
        rx = gridSize - 9; ry = gridSize - 6;
    }

    ctx.beginPath(); ctx.arc(x + lx, y + ly, eyeSize, 0, Math.PI*2); ctx.fill();
    ctx.beginPath(); ctx.arc(x + rx, y + ry, eyeSize, 0, Math.PI*2); ctx.fill();

    // Pupils
    ctx.fillStyle = '#1a1a2e';
    const pupilOffset = 1;
    ctx.beginPath(); ctx.arc(x + lx + dir.x*pupilOffset, y + ly + dir.y*pupilOffset, 1.5, 0, Math.PI*2); ctx.fill();
    ctx.beginPath(); ctx.arc(x + rx + dir.x*pupilOffset, y + ry + dir.y*pupilOffset, 1.5, 0, Math.PI*2); ctx.fill();
}

function drawBodyPart(x, y) {
    ctx.fillStyle = colors.snakeBody;
    ctx.beginPath();
    // Slightly smaller than grid for segmented look
    ctx.roundRect(x + 1, y + 1, gridSize - 2, gridSize - 2, 4);
    ctx.fill();
}

function createFood() {
    food = {
        x: Math.floor(Math.random() * tileCount),
        y: Math.floor(Math.random() * tileCount)
    };
    // Check if food spawned on snake
    snake.forEach(part => {
        if (part.x === food.x && part.y === food.y) createFood();
    });
}

function gameOver() {
    isGameRunning = false;
    cancelAnimationFrame(animationFrameId);
    
    // Draw Game Over Overlay
    ctx.fillStyle = 'rgba(0, 0, 0, 0.7)';
    ctx.fillRect(0, 0, canvas.width, canvas.height);
    
    ctx.fillStyle = 'white';
    ctx.font = '30px Arial';
    ctx.textAlign = 'center';
    ctx.fillText('Game Over!', canvas.width/2, canvas.height/2 - 20);
    ctx.font = '20px Arial';
    ctx.fillText(`Score: ${score}`, canvas.width/2, canvas.height/2 + 20);

    submitScore(score);
    startBtn.style.display = 'block';
    startBtn.textContent = 'Play Again';
}

async function submitScore(finalScore) {
    const token = localStorage.getItem('gachaToken');
    if (!token) {
        // alert("Please login to save your score!"); // Less intrusive
        return;
    }

    try {
        const response = await fetch('/api/games/snake/reward', {
            method: 'POST',
            headers: {
                'Content-Type': 'application/json',
                'Authorization': `Bearer ${token}`
            },
            body: JSON.stringify({ score: finalScore })
        });

        if (response.ok) {
            const data = await response.json();
            // Show toast instead of alert if possible, or just console
            console.log(`Rewards: +${data.reward} Gems, +${data.xp} XP!`);
            if (window.showToast) window.showToast(`+${data.reward} 💎 | +${data.xp} XP`);
            
            // Update UI
            if (window.updateUserInfo) window.updateUserInfo();
            if (window.loadLeaderboard) window.loadLeaderboard('snake');
        }
    } catch (error) {
        console.error('Error submitting score:', error);
    }
}

// Input Handling
document.addEventListener('keydown', (event) => {
    if (!isGameRunning) return;

    const keyMap = {
        37: { x: -1, y: 0 }, // Left
        38: { x: 0, y: -1 }, // Up
        39: { x: 1, y: 0 },  // Right
        40: { x: 0, y: 1 }   // Down
    };

    const dir = keyMap[event.keyCode];
    if (dir) {
        event.preventDefault();
        // Add to queue
        inputQueue.push(dir);
        // Limit queue size to prevent huge lag
        if (inputQueue.length > 3) inputQueue.pop();
    }
});

startBtn.addEventListener('click', initGame);

// Mobile Controls
function handleMobileControl(direction) {
    if (!isGameRunning) return;
    
    const dirMap = {
        'up': { x: 0, y: -1 },
        'down': { x: 0, y: 1 },
        'left': { x: -1, y: 0 },
        'right': { x: 1, y: 0 }
    };
    
    const dir = dirMap[direction];
    if (dir) {
        inputQueue.push(dir);
        if (inputQueue.length > 3) inputQueue.pop();
    }
}

const snakeUpBtn = document.getElementById('snakeUp');
const snakeDownBtn = document.getElementById('snakeDown');
const snakeLeftBtn = document.getElementById('snakeLeft');
const snakeRightBtn = document.getElementById('snakeRight');

if (snakeUpBtn) {
    const bindBtn = (btn, dir) => {
        btn.addEventListener('touchstart', (e) => { e.preventDefault(); handleMobileControl(dir); });
        btn.addEventListener('mousedown', (e) => { e.preventDefault(); handleMobileControl(dir); });
    };
    
    bindBtn(snakeUpBtn, 'up');
    bindBtn(snakeDownBtn, 'down');
    bindBtn(snakeLeftBtn, 'left');
    bindBtn(snakeRightBtn, 'right');
}
