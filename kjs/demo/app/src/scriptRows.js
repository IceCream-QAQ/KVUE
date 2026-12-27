/** @param {number} id @param {string} isbn */
export function scriptRow(id, isbn) {
  return {id, isbn, scriptOnly: true}
}
