class FlappyGame {
    constructor(canvasId, onGameOver) {
        this.canvas = document.getElementById(canvasId);
        this.ctx = this.canvas.getContext('2d');
        this.onGameOver = onGameOver;
        
        this.reset();
        
        // Bind events
        this.canvas.addEventListener('click', (e) => {
            e.preventDefault();
            this.jump();
        });
        
        this.canvas.addEventListener('touchstart', (e) => {
            e.preventDefault(); // Prevent scrolling
            this.jump();
        }, { passive: false });
        
        // Global key listener
        this.handleKeyDown = (e) => {
            if (e.code === 'Space' && this.isPlaying) {
                e.preventDefault();
                this.jump();
            }
        };
        document.addEventListener('keydown', this.handleKeyDown);
    }

    destroy() {
        this.stop();
        document.removeEventListener('keydown', this.handleKeyDown);
    }

    reset() {
        this.bird = {
            x: 60,
            y: this.canvas.height / 2,
            velocity: 0,
            gravity: 0.25, // Standard gravity
            jumpStrength: -4.6, // Snappy jump
            radius: 12,
            rotation: 0
        };
        
        this.pipes = [];
        this.clouds = [];
        this.score = 0;
        this.isPlaying = false;
        this.frames = 0;
        this.gameLoopId = null;
        
        // Game settings
        this.speed = 3; // Standard speed
        this.pipeGap = 130; // Standard gap
        this.pipeFrequency = 100; // Standard frequency
        this.groundHeight = 20;

        // Init clouds
        for (let i = 0; i < 3; i++) {
            this.clouds.push({
                x: Math.random() * this.canvas.width,
                y: Math.random() * (this.canvas.height / 2),
                speed: 0.2 + Math.random() * 0.3
            });
        }
    }

    start() {
        if (this.isPlaying) return;
        this.reset();
        this.isPlaying = true;
        this.bird.velocity = -2; // Small hop on start
        this.lastTime = performance.now();
        this.gameLoopId = requestAnimationFrame((t) => this.loop(t));
    }

    stop() {
        this.isPlaying = false;
        if (this.gameLoopId) {
            cancelAnimationFrame(this.gameLoopId);
            this.gameLoopId = null;
        }
    }

    jump() {
        if (!this.isPlaying) return;
        this.bird.velocity = this.bird.jumpStrength;
    }

    loop(timestamp) {
        if (!this.isPlaying) return;

        if (!this.lastTime) this.lastTime = timestamp;

        const elapsed = timestamp - this.lastTime;
        const fpsInterval = 1000 / 60; // Limit to 60 FPS

        if (elapsed > fpsInterval) {
            this.lastTime = timestamp - (elapsed % fpsInterval);
            this.update();
            this.draw();
        }

        this.gameLoopId = requestAnimationFrame((t) => this.loop(t));
    }

    update() {
        this.frames++;

        // Bird physics
        this.bird.velocity += this.bird.gravity;
        this.bird.y += this.bird.velocity;

        // Rotation based on velocity
        if (this.bird.velocity < 0) {
            this.bird.rotation = -25 * Math.PI / 180;
        } else {
            this.bird.rotation += 2 * Math.PI / 180;
            if (this.bird.rotation > 90 * Math.PI / 180) {
                this.bird.rotation = 90 * Math.PI / 180;
            }
        }

        // Cloud movement
        this.clouds.forEach(cloud => {
            cloud.x -= cloud.speed;
            if (cloud.x + 50 < 0) {
                cloud.x = this.canvas.width + 50;
                cloud.y = Math.random() * (this.canvas.height / 2);
            }
        });

        // Pipe generation
        if (this.frames % this.pipeFrequency === 0) {
            const minHeight = 50;
            const maxHeight = this.canvas.height - this.groundHeight - this.pipeGap - minHeight;
            const height = Math.floor(Math.random() * (maxHeight - minHeight + 1) + minHeight);
            
            this.pipes.push({
                x: this.canvas.width,
                y: height,
                width: 52,
                passed: false
            });
        }

        // Pipe movement and collision
        for (let i = 0; i < this.pipes.length; i++) {
            const pipe = this.pipes[i];
            pipe.x -= this.speed;

            // Collision detection (Circle vs Rect approximation)
            // We treat the bird as a square for pipe collision to be safe/simple, 
            // or we can do strict circle-rect. Let's do a slightly forgiving box.
            const birdLeft = this.bird.x - this.bird.radius + 4;
            const birdRight = this.bird.x + this.bird.radius - 4;
            const birdTop = this.bird.y - this.bird.radius + 4;
            const birdBottom = this.bird.y + this.bird.radius - 4;

            const pipeLeft = pipe.x;
            const pipeRight = pipe.x + pipe.width;
            const topPipeBottom = pipe.y;
            const bottomPipeTop = pipe.y + this.pipeGap;

            // Check collision with top pipe
            if (birdRight > pipeLeft && birdLeft < pipeRight && birdTop < topPipeBottom) {
                this.gameOver();
                return;
            }
            // Check collision with bottom pipe
            if (birdRight > pipeLeft && birdLeft < pipeRight && birdBottom > bottomPipeTop) {
                this.gameOver();
                return;
            }

            // Score update
            if (pipe.x + pipe.width < this.bird.x && !pipe.passed) {
                this.score++;
                pipe.passed = true;
            }

            // Remove off-screen pipes
            if (pipe.x + pipe.width < 0) {
                this.pipes.shift();
                i--;
            }
        }

        // Ground/Ceiling collision
        if (this.bird.y + this.bird.radius >= this.canvas.height - this.groundHeight) {
            this.bird.y = this.canvas.height - this.groundHeight - this.bird.radius;
            this.gameOver();
        }
        
        // Ceiling check (optional, usually you can fly over)
        if (this.bird.y - this.bird.radius < 0) {
            this.bird.y = this.bird.radius;
            this.bird.velocity = 0;
        }
    }

    draw() {
        // Clear canvas
        this.ctx.clearRect(0, 0, this.canvas.width, this.canvas.height);

        // Draw Sky Gradient
        const gradient = this.ctx.createLinearGradient(0, 0, 0, this.canvas.height);
        gradient.addColorStop(0, '#4ec0ca');
        gradient.addColorStop(1, '#87dce5');
        this.ctx.fillStyle = gradient;
        this.ctx.fillRect(0, 0, this.canvas.width, this.canvas.height);

        // Draw Clouds
        this.ctx.fillStyle = 'rgba(255, 255, 255, 0.8)';
        this.clouds.forEach(cloud => {
            this.ctx.beginPath();
            this.ctx.arc(cloud.x, cloud.y, 20, 0, Math.PI * 2);
            this.ctx.arc(cloud.x + 15, cloud.y - 10, 25, 0, Math.PI * 2);
            this.ctx.arc(cloud.x + 30, cloud.y, 20, 0, Math.PI * 2);
            this.ctx.fill();
        });

        // Draw Pipes
        this.pipes.forEach(pipe => {
            // Pipe Body Color
            this.ctx.fillStyle = '#73bf2e';
            this.ctx.strokeStyle = '#558c22';
            this.ctx.lineWidth = 2;

            // Top Pipe
            this.ctx.fillRect(pipe.x, 0, pipe.width, pipe.y);
            this.ctx.strokeRect(pipe.x, -2, pipe.width, pipe.y + 2); // +2 to hide top border
            
            // Top Pipe Cap
            this.ctx.fillRect(pipe.x - 2, pipe.y - 20, pipe.width + 4, 20);
            this.ctx.strokeRect(pipe.x - 2, pipe.y - 20, pipe.width + 4, 20);

            // Bottom Pipe
            const bottomPipeY = pipe.y + this.pipeGap;
            const bottomPipeHeight = this.canvas.height - bottomPipeY - this.groundHeight;
            this.ctx.fillRect(pipe.x, bottomPipeY, pipe.width, bottomPipeHeight);
            this.ctx.strokeRect(pipe.x, bottomPipeY, pipe.width, bottomPipeHeight);

            // Bottom Pipe Cap
            this.ctx.fillRect(pipe.x - 2, bottomPipeY, pipe.width + 4, 20);
            this.ctx.strokeRect(pipe.x - 2, bottomPipeY, pipe.width + 4, 20);
        });

        // Draw Ground
        this.ctx.fillStyle = '#ded895';
        this.ctx.fillRect(0, this.canvas.height - this.groundHeight, this.canvas.width, this.groundHeight);
        this.ctx.fillStyle = '#73bf2e'; // Grass top
        this.ctx.fillRect(0, this.canvas.height - this.groundHeight, this.canvas.width, 4);
        this.ctx.strokeStyle = '#cbb968';
        this.ctx.beginPath();
        this.ctx.moveTo(0, this.canvas.height - this.groundHeight);
        this.ctx.lineTo(this.canvas.width, this.canvas.height - this.groundHeight);
        this.ctx.stroke();

        // Draw Bird
        this.ctx.save();
        this.ctx.translate(this.bird.x, this.bird.y);
        this.ctx.rotate(this.bird.rotation);

        // Body
        this.ctx.fillStyle = '#f4ce42';
        this.ctx.beginPath();
        this.ctx.arc(0, 0, this.bird.radius, 0, Math.PI * 2);
        this.ctx.fill();
        this.ctx.strokeStyle = '#000';
        this.ctx.lineWidth = 1;
        this.ctx.stroke();

        // Eye
        this.ctx.fillStyle = '#fff';
        this.ctx.beginPath();
        this.ctx.arc(6, -6, 5, 0, Math.PI * 2);
        this.ctx.fill();
        this.ctx.stroke();
        this.ctx.fillStyle = '#000';
        this.ctx.beginPath();
        this.ctx.arc(8, -6, 2, 0, Math.PI * 2);
        this.ctx.fill();

        // Beak
        this.ctx.fillStyle = '#f46242';
        this.ctx.beginPath();
        this.ctx.moveTo(8, 2);
        this.ctx.lineTo(16, 6);
        this.ctx.lineTo(8, 10);
        this.ctx.fill();
        this.ctx.stroke();

        // Wing
        this.ctx.fillStyle = '#fff';
        this.ctx.beginPath();
        this.ctx.ellipse(-4, 4, 6, 4, 0, 0, Math.PI * 2);
        this.ctx.fill();
        this.ctx.stroke();

        this.ctx.restore();

        // Draw Score
        this.ctx.fillStyle = 'white';
        this.ctx.strokeStyle = 'black';
        this.ctx.lineWidth = 3;
        this.ctx.font = 'bold 40px Arial';
        this.ctx.textAlign = 'center';
        this.ctx.strokeText(this.score, this.canvas.width / 2, 60);
        this.ctx.fillText(this.score, this.canvas.width / 2, 60);
    }

    gameOver() {
        this.stop();
        if (this.onGameOver) {
            this.onGameOver(this.score);
        }
    }
}
