const Brand = ({ className = '' }) => (
  <div className={`brand-lockup ${className}`}>
    <svg
      className="brand-mark"
      viewBox="0 0 40 40"
      fill="none"
      aria-hidden="true"
    >
      <path d="M4 13.5 20 5l16 8.5" stroke="currentColor" strokeWidth="2" />
      <path d="M7 16h26M10 34V18m7 16V18m7 16V18m7 16V18M5 36h30" stroke="currentColor" strokeWidth="2" />
    </svg>
    <span className="brand-copy">
      <strong>BankHub</strong>
      <span>Secure Banking</span>
    </span>
  </div>
);

export default Brand;
