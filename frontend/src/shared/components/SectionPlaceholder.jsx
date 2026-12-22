function SectionPlaceholder({ id, title, owner, description }) {
  return (
    <section id={id}>
      <h2>{title}</h2>
      <p>{description}</p>
      <small>Modulo asignado: {owner}</small>
    </section>
  )
}

export default SectionPlaceholder
