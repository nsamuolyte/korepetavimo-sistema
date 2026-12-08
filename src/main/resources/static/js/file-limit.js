// Įspėja dar prieš siunčiant, jei pasirinktas failas didesnis nei leidžiama (NFR-VI6, VIR-P4).
document.querySelectorAll('input[type=file][data-max-bytes]').forEach(function (input) {
    input.addEventListener('change', function () {
        var file = input.files[0];
        var tooBig = Boolean(file) && file.size > Number(input.dataset.maxBytes);
        input.setCustomValidity(tooBig ? 'Failas per didelis – leidžiama įkelti iki 20 MB.' : '');
        var message = input.parentElement.querySelector('.file-size-error');
        if (message) {
            message.classList.toggle('d-none', !tooBig);
        }
    });
});
