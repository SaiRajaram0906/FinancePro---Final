/**
 * FinancePro - UI JS (Phase 5)
 */

document.addEventListener('DOMContentLoaded', () => {
    // 1. Toast Notifications (Auto-dismiss)
    const alerts = document.querySelectorAll('.fp-alert');
    alerts.forEach(alert => {
        // Add close button
        const closeBtn = document.createElement('button');
        closeBtn.innerHTML = '<i class="fa-solid fa-xmark"></i>';
        closeBtn.style.cssText = 'background:transparent; border:none; color:inherit; opacity:0.7; cursor:pointer; position:absolute; right:12px; top:12px;';
        closeBtn.onclick = () => alert.remove();
        alert.style.position = 'relative';
        alert.appendChild(closeBtn);

        // Auto dismiss after 4 seconds
        setTimeout(() => {
            alert.style.transition = 'opacity 0.4s ease';
            alert.style.opacity = '0';
            setTimeout(() => alert.remove(), 400);
        }, 4000);
    });

    // 2. Loading Spinner on Form Submit
    const forms = document.querySelectorAll('form');
    forms.forEach(form => {
        form.addEventListener('submit', (e) => {
            // Check if form is valid
            if(!form.checkValidity()) return;
            
            const submitBtn = form.querySelector('button[type="submit"]');
            if (submitBtn) {
                const originalHtml = submitBtn.innerHTML;
                submitBtn.innerHTML = '<i class="fa-solid fa-spinner fa-spin"></i> Processing...';
                submitBtn.disabled = true;
                submitBtn.style.opacity = '0.8';
                
                // Fallback timeout in case of error
                setTimeout(() => {
                    submitBtn.innerHTML = originalHtml;
                    submitBtn.disabled = false;
                    submitBtn.style.opacity = '1';
                }, 5000);
            }
        });
    });

    // 3. Mobile Sidebar Toggle
    const sidebar = document.getElementById('fpSidebar');
    const toggleBtn = document.createElement('button');
    toggleBtn.innerHTML = '<i class="fa-solid fa-bars"></i>';
    toggleBtn.className = 'btn-fp btn-fp-outline btn-fp-sm sidebar-toggle-btn d-md-none';
    toggleBtn.style.cssText = 'position:absolute; left:20px; top:16px; z-index:100;';
    
    // Check if we have a topbar to insert it to
    const topbarTitle = document.querySelector('.topbar-title');
    if (topbarTitle && window.innerWidth <= 768) {
        topbarTitle.parentNode.insertBefore(toggleBtn, topbarTitle);
        topbarTitle.style.paddingLeft = '40px'; // make room
    }

    if (sidebar) {
        toggleBtn.addEventListener('click', (e) => {
            e.stopPropagation();
            sidebar.classList.toggle('mobile-open');
        });

        // Close on outside click
        document.addEventListener('click', (e) => {
            if (window.innerWidth <= 768 && sidebar.classList.contains('mobile-open') && !sidebar.contains(e.target) && e.target !== toggleBtn) {
                sidebar.classList.remove('mobile-open');
            }
        });
    }

    // 4. Dark Mode Init
    const currentTheme = localStorage.getItem('fp_theme') || 'light';
    if (currentTheme === 'dark') {
        document.body.classList.add('dark-theme');
    }
});

// Dark mode toggle function
function toggleTheme() {
    const isDark = document.body.classList.toggle('dark-theme');
    localStorage.setItem('fp_theme', isDark ? 'dark' : 'light');
}
