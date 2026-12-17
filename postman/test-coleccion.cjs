const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');

const collection = JSON.parse(fs.readFileSync(path.join(__dirname, 'MODOC.postman_collection.json'), 'utf8'));
const requests = collection.item.flatMap(folder => folder.item);
const find = name => {
  const item = requests.find(request => request.name === name);
  assert.ok(item, `Falta la petición ${name}`);
  return item;
};

assert.equal(collection.info.schema, 'https://schema.getpostman.com/json/collection/v2.1.0/collection.json');
assert.equal(collection.auth.type, 'bearer');
for (const key of ['usuario', 'password', 'token', 'ordenId']) {
  assert.equal(collection.variable.find(variable => variable.key === key)?.value, '');
}

for (const [name, method, url] of [
  ['Login', 'POST', '/auth/login'],
  ['Registrar usuario', 'POST', '/auth/register'],
  ['Usuario actual', 'GET', '/auth/me'],
  ['Cerrar sesión', 'POST', '/auth/logout'],
  ['Listar órdenes', 'GET', '/api/ordenes?page=0&size=10'],
  ['Crear orden', 'POST', '/api/ordenes'],
  ['Obtener orden', 'GET', '/api/ordenes/{{ordenId}}'],
  ['Actualizar orden', 'PUT', '/api/ordenes/{{ordenId}}'],
  ['Eliminar orden', 'DELETE', '/api/ordenes/{{ordenId}}'],
  ['Enviar orden', 'PUT', '/api/ordenes/{{ordenId}}/enviar'],
  ['Aprobar orden', 'PUT', '/api/ordenes/{{ordenId}}/aprobar'],
  ['Rechazar orden', 'PUT', '/api/ordenes/{{ordenId}}/rechazar'],
  ['Corregir orden', 'PUT', '/api/ordenes/{{ordenId}}/corregir'],
  ['Descargar PDF', 'GET', '/api/ordenes/{{ordenId}}/pdf']
]) {
  const request = find(name).request;
  assert.equal(request.method, method);
  assert.equal(typeof request.url === 'string' ? request.url : request.url.raw, `{{baseUrl}}${url}`);
  if (request.body) JSON.parse(request.body.raw);
}

for (const [name, status, response, key, value] of [
  ['Login', 200, { token: 'token-de-prueba' }, 'token', 'token-de-prueba'],
  ['Crear orden', 201, { id: 42 }, 'ordenId', '42']
]) {
  const script = find(name).event.find(event => event.listen === 'test').script.exec.join('\n');
  const saved = {};
  const pm = {
    response: { code: status, json: () => response },
    collectionVariables: {
      set: (k, v) => { saved[k] = v; },
      unset: k => { delete saved[k]; }
    },
    test: () => {}
  };
  vm.runInNewContext(script, { pm });
  assert.equal(saved[key], value);
  pm.response.code = 400;
  vm.runInNewContext(script, { pm });
  assert.equal(saved[key], undefined);
}
for (const name of ['Login', 'Registrar usuario']) {
  const script = find(name).event.find(event => event.listen === 'prerequest').script.exec.join('\n');
  let raw = find(name).request.body.raw;
  const variables = { usuario: 'usuario"prueba', password: 'clave\\prueba' };
  const pm = {
    variables: { get: key => variables[key] },
    request: { body: { raw, update: value => { raw = value; } } }
  };
  vm.runInNewContext(script, { pm, JSON });
  const body = JSON.parse(raw);
  assert.equal(body.usuario, variables.usuario);
  assert.equal(body.password, variables.password);
}
console.log('Colección Postman validada');
